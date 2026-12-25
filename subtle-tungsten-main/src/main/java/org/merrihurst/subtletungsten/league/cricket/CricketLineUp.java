package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.LineUp;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.subtletungsten.league.cricket.rules.SeasonRules;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.model.players.Team;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Cricket's {@link LineUp}: the {@link SquadSelector}'s XI, and what a {@link Selection} becomes when the match
 * engine plays it. It holds only the season's limit of overseas players, so one serves every career whose season has
 * the standard limit, and {@link #forSeason} gives the others theirs.
 */
@Component
public final class CricketLineUp implements LineUp {

    /** For tests and for callers outside Spring, which has its own; it holds nothing, so either serves. */
    public static final CricketLineUp INSTANCE = new CricketLineUp();

    private final int maxOverseas;

    public CricketLineUp() {
        this(SquadSelector.MAX_OVERSEAS);
    }

    private CricketLineUp(int maxOverseas) {
        this.maxOverseas = maxOverseas;
    }

    /**
     * The line-up under the League's limit of overseas players for the career's season.
     */
    @Override
    public LineUp forSeason(Career career) {
        int limit = SeasonRules.of(career).maxOverseas();
        return limit == maxOverseas ? this : new CricketLineUp(limit);
    }

    @Override
    public Selection select(List<Candidate> roster, Fixture fixture) {
        return SquadSelector.select(roster, fixture, maxOverseas);
    }

    @Override
    public int size() {
        return SquadSelector.XI;
    }

    @Override
    public int fewest() {
        return Team.FEWEST;
    }

    @Override
    public boolean standsIn(Candidate specialist) {
        return !Cricketer.player(specialist.player()).wicketkeeper();
    }

    @Override
    public int squadMinimum() {
        return Squad.MIN_PLAYERS;
    }

    @Override
    public int squadMaximum() {
        return Squad.MAX_PLAYERS;
    }

    /**
     * Everyone the club could pick, as its match would find them, from the same matchmaking that sets the match up.
     */
    @Override
    public List<Candidate> candidates(Career career, Clubs clubs, MarketBook book, int clubId, Fixture fixture) {
        return new Matchmaking(career, clubs, book, _ -> null)
                .candidates(clubId, fixture, career.squads().conditions());
    }

    @Override
    public String wrongSize() {
        return "An XI is eleven different players";
    }

    /**
     * Refuses an XI with more overseas players than the limit, or without a keeper. Somebody who doesn't keep wicket may
     * only stand in as one when none of the club's keepers can play.
     */
    @Override
    public Optional<String> refusal(Selection selection, Map<Integer, Candidate> players) {
        if (selection.xi().stream().filter(id -> players.get(id).player().overseas()).count()
                > maxOverseas) {
            return Optional.of("An XI has at most " + maxOverseas + " overseas players");
        }
        if (selection.specialistId() == null) {
            return Optional.of("An XI needs a wicketkeeper");
        }
        LeaguePlayer keeper = players.get(selection.specialistId()).player();
        if (!Cricketer.player(keeper).wicketkeeper() && players.values().stream()
                .anyMatch(c -> Cricketer.player(c.player()).wicketkeeper())) {
            return Optional.of(keeper.name() + " isn't a wicketkeeper");
        }
        return Optional.empty();
    }

    /**
     * Whoever of the XI would best captain it ({@link Team#bestCaptain}).
     */
    @Override
    public Integer selectorsCaptain(Selection selection, Map<Integer, Candidate> players) {
        return captainIn(new Selection(selection.squad(), selection.xi(), selection.specialistId()),
                List.copyOf(players.values()));
    }

    /**
     * @return the id of who captains: the one chosen, or whoever of the XI would best captain it, or {@code null} if
     * nobody would (see {@link Team#bestCaptain})
     */
    public static Integer captainIn(Selection selection, List<Candidate> roster) {
        if (selection.captainId() != null) {
            return selection.captainId();
        }
        Map<Integer, Candidate> candidates = byId(roster);
        Player best = Team.bestCaptain(selection.xi().stream()
                .map(id -> Cricketer.player(candidates.get(id).player())).toList());
        return best == null ? null : selection.xi().stream()
                .filter(id -> Cricketer.player(candidates.get(id).player()).equals(best)).findFirst().orElseThrow();
    }

    /**
     * @param roster the club's players, with their condition
     * @return the match squad, whose default XI is the selected one
     */
    public static Squad matchSquad(Selection selection, List<Candidate> roster, String name, long id) {
        Map<Integer, Player> players = byId(roster).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> Cricketer.player(e.getValue().player())));
        return new Squad(selection.squad().stream().map(players::get).toList(), name, id,
                selection.xi().stream().map(player -> players.get(player).name()).collect(Collectors.toSet()));
    }

    /**
     * @return the XI as the match engine plays it, in each player's form for the day, drawn in batting order
     */
    public static Team team(Selection selection, List<Candidate> roster, String name, long id,
                            RandomGenerator random) {
        Map<Integer, Candidate> candidates = byId(roster);
        List<Integer> xi = selection.xi();
        Integer keeper = Objects.requireNonNull(selection.specialistId(), "A cricket XI needs a wicketkeeper");
        List<Player> players = xi.stream().map(candidates::get)
                .map(c -> {
                    Player formed = Cricketer.player(c.player())
                            .withForm(CricketConditioning.INSTANCE.matchForm(c.condition(), random));
                    return keeper == c.player().id() ? formed.withTheGloves() : formed;
                })
                .toList();
        Team team = new Team(players, name, id, players.get(xi.indexOf(keeper)));
        return team.captainedBy(selection.captainId() == null ? Team.bestCaptain(players)
                : players.get(xi.indexOf(selection.captainId())));
    }

    private static Map<Integer, Candidate> byId(List<Candidate> roster) {
        Function<Candidate, LeaguePlayer> player = Candidate::player;
        return roster.stream().collect(Collectors.toMap(player.andThen(LeaguePlayer::id), Function.identity()));
    }
}
