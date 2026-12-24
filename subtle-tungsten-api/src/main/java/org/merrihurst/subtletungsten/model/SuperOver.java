package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What makes a {@link Match} a super over: the tied match it settles, and who may bat and bowl in it. A super over is a
 * match of its own, of {@link MatchType#SUPER_OVER}, so that nothing in it counts towards the match it settles.
 * {@link SuperOvers} says when there's one to play and makes it.
 *
 * @param matchId        the id of the tied match
 * @param number         which of that match's super overs it is, from 1
 * @param battingFirstId the id of the side that bats first, which batted second in what was tied before it
 * @param sides          both sides
 */
public record SuperOver(long matchId, int number, long battingFirstId, List<Side> sides) {

    /**
     * How many batters a side names. The over ends when all but one of them are out.
     */
    public static final int BATTERS = 3;

    /**
     * A side in a super over. Players are given by name, as they're unique within a side.
     *
     * @param batters    the batters the user named for it, in the order they go in, or none if it's to send in its
     *                   {@linkplain #best best}, as the computer's side does
     * @param cannotBat  who may not bat: anyone hurt too badly in the match, or out in an earlier super over
     * @param hurt       who was hurt in the match, so can't bowl
     * @param haveBowled who bowled an earlier super over, so may not bowl another
     */
    public record Side(long teamId, List<String> batters, Set<String> cannotBat, Set<String> hurt,
                       Set<String> haveBowled) {
        public Side {
            batters = List.copyOf(Objects.requireNonNull(batters, "batters"));
            cannotBat = Set.copyOf(Objects.requireNonNull(cannotBat, "cannotBat"));
            hurt = Set.copyOf(Objects.requireNonNull(hurt, "hurt"));
            haveBowled = Set.copyOf(Objects.requireNonNull(haveBowled, "haveBowled"));
            if (!batters.isEmpty() && (batters.size() != BATTERS || new HashSet<>(batters).size() != BATTERS)) {
                throw new IllegalArgumentException("Please choose " + BATTERS + " different batters");
            }
        }
    }

    public SuperOver {
        sides = List.copyOf(Objects.requireNonNull(sides, "sides"));
        if (number < 1) {
            throw new IllegalArgumentException("Super overs count from 1, not " + number);
        }
        if (sides.size() != 2 || sides.stream().noneMatch(s -> s.teamId() == battingFirstId)) {
            throw new IllegalArgumentException("A super over has two sides, one of which bats first");
        }
    }

    /**
     * @return this super over, settling the match with another id, as one brought in from a file has
     */
    public SuperOver settling(long newMatchId) {
        return new SuperOver(newMatchId, number, battingFirstId, sides);
    }

    public Side side(Team team) {
        return sides.stream().filter(s -> s.teamId() == team.id()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(team.name() + " aren't in this super over"));
    }

    /**
     * @return the side's players who may bat, in batting order
     */
    public List<Player> eligible(Team team) {
        Set<String> cannotBat = side(team).cannotBat();
        return team.players().stream().filter(p -> !cannotBat.contains(p.name())).toList();
    }

    /**
     * @return the best batters the side can send in, best first
     */
    public List<Player> best(Team team) {
        return eligible(team).stream()
                .sorted(Comparator.comparingInt((Player p) -> p.battingAttributes().overallRating()).reversed())
                .limit(BATTERS).toList();
    }

    /**
     * @param batters the names of the side's batters, in the order they go in
     * @throws IllegalArgumentException if they aren't {@link #BATTERS} different players of the side who may bat
     */
    public SuperOver naming(Team team, List<String> batters) {
        Side side = side(team);
        List<String> eligible = eligible(team).stream().map(Player::name).toList();
        for (String batter : batters) {
            if (!eligible.contains(batter)) {
                throw new IllegalArgumentException(batter + " can't bat in this super over");
            }
        }
        if (batters.size() != BATTERS) {
            throw new IllegalArgumentException("Please choose " + BATTERS + " different batters");
        }
        Side named = new Side(side.teamId(), batters, side.cannotBat(), side.hurt(), side.haveBowled());
        return new SuperOver(matchId, number, battingFirstId,
                sides.stream().map(s -> s.teamId() == team.id() ? named : s).toList());
    }

    /**
     * @return the side with its batters for the super over at the top of the order
     */
    Team lineUp(Team team) {
        List<String> named = side(team).batters();
        List<Player> batters = named.isEmpty() ? best(team) : named.stream()
                .map(name -> team.players().stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow(
                        () -> new IllegalArgumentException(name + " isn't in the " + team.name() + " XI"))).toList();
        List<Player> order = new ArrayList<>(batters);
        team.players().stream().filter(p -> !batters.contains(p)).forEach(order::add);
        return new Team(List.copyOf(order), team.name(), team.id(), team.wicketkeeper(), team.captain());
    }
}
