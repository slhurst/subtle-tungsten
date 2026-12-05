package org.merrihurst.subtletungsten.persistence;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedBall;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedBatting;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedBowling;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFielding;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedInnings;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedMissedChance;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPartOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPlayer;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedTeam;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedToss;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Turns matches into the saved format and back.
 * <p>
 * An {@link Innings} is mutable and this doesn't lock it, so a caller saving a match that's being played must hold the
 * latest innings' lock while it's copied or encoded.
 */
public final class MatchMapper {

    /**
     * The version of the format that's written, to be stored alongside the JSON.
     */
    public static final int FORMAT_VERSION = 1;

    /**
     * Not the web layer's mapper, so that configuring that can't change the saved format. It's strict, so that JSON
     * that doesn't fit the records is refused rather than loaded with parts of the match missing.
     */
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                    DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .build();

    private MatchMapper() {
    }

    /**
     * @return the match as JSON in version {@link #FORMAT_VERSION} of the format
     */
    public static String encode(Match match) {
        return JSON.writeValueAsString(toSaved(match));
    }

    /**
     * @param formatVersion the version of the format the JSON is in
     * @return the match, with each innings ready to be played on
     * @throws IllegalArgumentException if the version isn't known, or the JSON doesn't describe a possible match
     * @throws tools.jackson.core.JacksonException if the JSON can't be read as that version of the format
     */
    public static Match decode(int formatVersion, String json) {
        if (formatVersion != FORMAT_VERSION) {
            throw new IllegalArgumentException("Unknown match format version " + formatVersion);
        }
        return fromSaved(JSON.readValue(json, SavedMatch.class));
    }

    /**
     * @return a copy of the match as it is now, which later play doesn't change
     */
    public static SavedMatch toSaved(Match match) {
        Toss toss = match.toss();
        return new SavedMatch(match.id(), match.type(),
                toss == null ? null : new SavedToss(toss.landed(), toss.winner().id(),
                        toss.battingFirst() == null ? null : toss.battingFirst().id()),
                saved(match.playerTeam()), saved(match.opposingTeam()),
                match.inningses().stream().map(MatchMapper::saved).toList());
    }

    /**
     * @return the match, with each innings ready to be played on
     * @throws IllegalArgumentException if it refers to a team or player that isn't there, names a player twice in a
     *                                  side, has a side bowl to itself, or holds values the domain doesn't allow. It isn't checked that the
     *                                  inningses could have been played in that order
     */
    public static Match fromSaved(SavedMatch saved) {
        Side player = Side.of(saved.playerTeam());
        Side opposition = Side.of(saved.opposingTeam());
        Function<Long, Side> sides = id -> {
            if (id == player.team().id()) {
                return player;
            }
            if (id == opposition.team().id()) {
                return opposition;
            }
            throw new IllegalArgumentException("Team " + id + " isn't playing in match " + saved.id());
        };
        SavedToss savedToss = saved.toss();
        Toss toss = savedToss == null ? null : new Toss(savedToss.landed(), sides.apply(savedToss.winnerTeamId()).team(),
                savedToss.battingFirstTeamId() == null ? null : sides.apply(savedToss.battingFirstTeamId()).team());
        Match match = new Match(saved.id(), ImmutableList.of(), player.team(), opposition.team(), saved.type(), toss);
        for (SavedInnings innings : saved.inningses()) {
            // The match so far is as it was when this innings started, which is what the declaration rule is made from
            match = match.withInnings(innings(match, innings, sides.apply(innings.battingTeamId()),
                    sides.apply(innings.bowlingTeamId())));
        }
        return match;
    }

    private static SavedTeam saved(Team team) {
        return new SavedTeam(team.id(), team.name(), name(team.wicketkeeper()),
                team.players().stream().map(MatchMapper::saved).toList());
    }

    private static SavedPlayer saved(Player player) {
        BattingAttributes batting = player.battingAttributes();
        BowlingAttributes bowling = player.bowlingAttributes();
        return new SavedPlayer(player.name(),
                new SavedBatting(batting.overallRating(), batting.seamAbility(), batting.spinAbility(),
                        batting.aggressiveAbility(), batting.defensiveAbility(), batting.hand()),
                new SavedBowling(bowling.overallRating(), bowling.arm(), bowling.style(), bowling.speedInMph()),
                player.wicketkeeper(), player.form(),
                new SavedFielding(player.fielding().fielding(), player.fielding().keeping()));
    }

    private static SavedInnings saved(Innings innings) {
        Map<String, BattingAggression> aggression = new LinkedHashMap<>();
        for (Player batter : innings.getBattingTeam().players()) {
            if (innings.getAggression(batter) != BattingAggression.NEUTRAL) {
                aggression.put(batter.name(), innings.getAggression(batter));
            }
        }
        PartOver partOver = innings.getPartOver();
        return new SavedInnings(innings.getBattingTeam().id(), innings.getBowlingTeam().id(),
                innings.getOvers().stream().map(MatchMapper::saved).toList(),
                partOver == null ? null : new SavedPartOver(name(partOver.bowler()), saved(partOver.balls()),
                        name(partOver.striker()), name(partOver.nonStriker())),
                innings.getStatus(), innings.isDeclared(), innings.getRunsToWin(), innings.getMaxOvers(), aggression);
    }

    private static SavedOver saved(Over over) {
        return new SavedOver(name(over.bowler()), saved(over.ballResults()), name(over.nextOverStriker()),
                name(over.nextOverNonStriker()));
    }

    private static List<SavedBall> saved(ImmutableList<BallResult> balls) {
        return balls.stream().map(MatchMapper::saved).toList();
    }

    private static SavedBall saved(BallResult ball) {
        MissedChance missed = ball.missed();
        return new SavedBall(ball.runs(), ball.wicket(), name(ball.batter()), ball.wicketType(), name(ball.fielder()),
                ball.extra(), name(ball.nonStriker()), ball.nonStrikerOut(),
                missed == null ? null : new SavedMissedChance(missed.type(), name(missed.fielder())));
    }

    private static String name(Player player) {
        return player == null ? null : player.name();
    }

    /**
     * A restored XI, with its players by name. Each side has its own, as the other may have a namesake.
     */
    private record Side(Team team, Map<String, Player> byName) {

        static Side of(SavedTeam saved) {
            List<Player> players = saved.players().stream().map(MatchMapper::player).toList();
            // Players are identified by name, so two of the same name in a side couldn't be told apart
            Map<String, Player> byName = players.stream().collect(Collectors.toMap(Player::name, Function.identity(),
                    (first, _) -> {
                        throw new IllegalArgumentException(first.name() + " is in the " + saved.name() + " XI twice");
                    }));
            Player keeper = find(byName, saved.name(), saved.wicketkeeper());
            return new Side(new Team(players, saved.name(), saved.id(), keeper), byName);
        }

        /**
         * @return the player, or {@code null} if there's no name
         */
        Player player(String name) {
            return find(byName, team.name(), name);
        }

        private static Player find(Map<String, Player> byName, String teamName, String name) {
            if (name == null) {
                return null;
            }
            Player player = byName.get(name);
            if (player == null) {
                throw new IllegalArgumentException(name + " isn't in the " + teamName + " XI");
            }
            return player;
        }
    }

    private static Player player(SavedPlayer saved) {
        SavedBatting batting = saved.batting();
        SavedBowling bowling = saved.bowling();
        return new Player(saved.name(),
                new BattingAttributes(batting.overallRating(), batting.seamAbility(), batting.spinAbility(),
                        batting.aggressiveAbility(), batting.defensiveAbility(), batting.hand()),
                new BowlingAttributes(bowling.overallRating(), bowling.arm(), bowling.style(), bowling.speedInMph()),
                saved.wicketkeeper(), saved.form(),
                new FieldingAttributes(saved.fielding().fielding(), saved.fielding().keeping()));
    }

    private static Innings innings(Match before, SavedInnings saved, Side batting, Side bowling) {
        if (batting.equals(bowling)) {
            throw new IllegalArgumentException("A team can't bowl to itself");
        }
        List<Over> overs = saved.overs().stream()
                .map(over -> new Over(bowling.player(over.bowler()), balls(over.balls(), batting, bowling),
                        batting.player(over.nextOverStriker()), batting.player(over.nextOverNonStriker())))
                .toList();
        SavedPartOver savedPartOver = saved.partOver();
        PartOver partOver = savedPartOver == null ? null : new PartOver(bowling.player(savedPartOver.bowler()),
                balls(savedPartOver.balls(), batting, bowling), batting.player(savedPartOver.striker()),
                batting.player(savedPartOver.nonStriker()));
        Map<Player, BattingAggression> aggression = saved.aggression().entrySet().stream()
                .collect(Collectors.toMap(e -> batting.player(e.getKey()), Map.Entry::getValue));
        return Innings.restore(bowling.team(), batting.team(), DeclarationRule.forCaptainOf(before, batting.team()),
                before.type(), new Innings.State(overs, partOver, saved.status(), saved.declared(), saved.runsToWin(),
                        saved.maxOvers(), aggression));
    }

    private static ImmutableList<BallResult> balls(List<SavedBall> saved, Side batting, Side bowling) {
        return saved.stream().map(ball -> {
            SavedMissedChance missed = ball.missed();
            return new BallResult(ball.runs(), ball.wicket(), batting.player(ball.batter()), ball.wicketType(),
                    bowling.player(ball.fielder()), ball.extra(), batting.player(ball.nonStriker()),
                    ball.nonStrikerOut(),
                    missed == null ? null : new MissedChance(missed.type(), bowling.player(missed.fielder())));
        }).collect(ImmutableList.toImmutableList());
    }
}
