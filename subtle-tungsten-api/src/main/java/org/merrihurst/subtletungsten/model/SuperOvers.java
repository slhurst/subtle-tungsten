package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The super overs of a match, each a match of its own, and whether they've settled it. Nothing here is saved: it follows
 * from the matches. Call its methods once the match is over.
 *
 * @param match  the match they settle, if it's tied
 * @param played its super overs so far, in order, the last of which may still be under way
 */
public record SuperOvers(Match match, List<Match> played) {

    /**
     * How many super overs are played before the sides give up on them.
     */
    public static final int MOST = 3;

    public SuperOvers {
        played = List.copyOf(played);
    }

    /**
     * @param others matches among which to look for the match's super overs
     */
    public static SuperOvers of(Match match, Collection<Match> others) {
        return new SuperOvers(match, others.stream()
                .filter(m -> m.isSuperOver() && m.superOver().matchId() == match.id())
                .sorted(Comparator.comparingInt(m -> m.superOver().number())).toList());
    }

    /**
     * @return the super over that has been started but isn't over
     */
    public Optional<Match> underWay() {
        return played.isEmpty() || played.getLast().isComplete() ? Optional.empty() : Optional.of(played.getLast());
    }

    /**
     * @return the side that won the last super over, if one has been won
     */
    public Optional<Team> winner() {
        return played.isEmpty() ? Optional.empty()
                : Optional.ofNullable(played.getLast().result()).map(MatchResult::winner);
    }

    /**
     * @return whether as many super overs as there can be have been played, and every one was tied
     */
    public boolean allTied() {
        return played.size() >= MOST && underWay().isEmpty() && winner().isEmpty();
    }

    /**
     * @return whether the match is tied and there's a super over to play, or to finish
     */
    public boolean due() {
        MatchResult result = match.result();
        return result != null && result.isTie() && match.tieBreak().rule() != TieBreak.Rule.STANDS
                && winner().isEmpty() && !allTied();
    }

    /**
     * @return whether nothing can follow the match until a super over has been played
     */
    public boolean awaited() {
        return match.tieBreak().rule() == TieBreak.Rule.MUST_BE_SETTLED && due();
    }

    /**
     * @return the match's result in a line, with how its super overs settled it, e.g.
     * {@code Match tied (Kent won the super over)}, or {@code null} while it's in progress
     */
    public String summary() {
        MatchResult result = match.result();
        if (result == null) {
            return null;
        }
        if (winner().isPresent()) {
            return result.summary() + " (" + winner().get().name() + " won the super over)";
        }
        return allTied() ? result.summary() + " (as were " + MOST + " super overs)" : result.summary();
    }

    /**
     * Makes the next super over, as the playing conditions have it: the side that batted second in the match, or in the
     * super over before, bats first, nobody out in an earlier one bats again, and nobody who bowled one bowls again.
     * It's played on the worn pitch in the weather after the match, by the sides as they ended it. Nobody is hurt in
     * one.
     *
     * @param id the new match's
     * @throws IllegalStateException if there's none to play, or one is still under way
     */
    public Match next(long id) {
        if (!due() || underWay().isPresent()) {
            throw new IllegalStateException("There's no super over to start in match " + match.id());
        }
        Team player = match.asItStands(match.playerTeam());
        Team opposition = match.asItStands(match.opposingTeam());
        long battingFirst = (played.isEmpty() ? match : played.getLast()).getLatestInnings().getBattingTeam().id();
        MatchFitness fitness = match.fitness();
        return new Match(id, ImmutableList.of(), player, opposition, MatchType.SUPER_OVER, null,
                match.weather().withStoppages(List.of()), match.surface(),
                new MatchFitness(fitness.carried(), Map.of(), fitness.nerves(), 0, fitness.confidence(),
                        fitness.history()),
                match.ground(), match.category(), match.reservesLeft(), match.difficulty(),
                new TieBreak(TieBreak.Rule.STANDS, new SuperOver(match.id(), played.size() + 1, battingFirst,
                        List.of(side(player), side(opposition)))), false);
    }

    private SuperOver.Side side(Team team) {
        Set<String> cannotBat = new HashSet<>();
        match.inningses().forEach(innings -> innings.getHurt().forEach(p -> cannotBat.add(p.name())));
        cannotBat.retainAll(names(team));
        Set<String> out = new HashSet<>(cannotBat);
        Set<String> haveBowled = new HashSet<>();
        for (Match superOver : played) {
            for (Innings innings : superOver.inningses()) {
                boolean batting = innings.getBattingTeam().equals(team);
                innings.getOvers().forEach(over -> {
                    if (batting) {
                        over.ballResults().stream().filter(BallResult::wicket)
                                .forEach(ball -> out.add(ball.dismissed().name()));
                    } else {
                        haveBowled.add(over.bowler().name());
                    }
                });
            }
        }
        // A side with too few left to bat, or nobody left to bowl, would never finish, so the earlier super overs are
        // forgotten, and then who's hurt
        int size = team.players().size();
        Set<String> notBatting = size - out.size() >= SuperOver.BATTERS ? out
                : size - cannotBat.size() >= SuperOver.BATTERS ? cannotBat : Set.of();
        Set<String> hurt = match.injured().stream().map(Player::name).filter(names(team)::contains)
                .collect(Collectors.toSet());
        boolean anyoneToBowl = team.players().stream().anyMatch(p -> !p.equals(team.wicketkeeper())
                && !hurt.contains(p.name()) && !haveBowled.contains(p.name()));
        return new SuperOver.Side(team.id(), List.of(), notBatting, hurt, anyoneToBowl ? haveBowled : Set.of());
    }

    private static Set<String> names(Team team) {
        return team.players().stream().map(Player::name).collect(Collectors.toSet());
    }
}
