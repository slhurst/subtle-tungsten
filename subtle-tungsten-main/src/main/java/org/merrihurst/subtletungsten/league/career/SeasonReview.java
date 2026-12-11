package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a season leaves behind for the review page: each division's final table and the players of the year. The
 * results themselves go when the season does, so this is made as it ends.
 *
 * @param tables the final tables, each in order from the top
 * @param awards the awards, in the order they are shown
 */
public record SeasonReview(Map<Division, List<Row>> tables, List<Award> awards) {

    /**
     * @param position from 1
     */
    public record Row(int position, int clubId, int played, int won, int lost, int drawn, int points) {
    }

    /**
     * @param player the winner's name, kept as text so that it outlives the player
     * @param figure what earned it, e.g. {@code 812 runs}
     */
    public record Award(String title, String player, int clubId, String figure) {
    }

    public SeasonReview {
        Map<Division, List<Row>> copy = new EnumMap<>(Division.class);
        if (tables != null) {
            tables.forEach((division, rows) -> copy.put(division, List.copyOf(rows)));
        }
        tables = java.util.Collections.unmodifiableMap(copy);
        awards = awards == null ? List.of() : List.copyOf(awards);
    }

    /**
     * Reviews the season the career has just played, before its results are cleared.
     */
    public static SeasonReview of(Career career, Map<Division, LeagueTable> finals) {
        Map<Division, List<Row>> tables = new EnumMap<>(Division.class);
        finals.forEach((division, table) -> tables.put(division, table.standings().stream().map(SeasonReview::row)
                .toList()));
        return new SeasonReview(tables, awards(career));
    }

    private static Row row(Standing s) {
        return new Row(s.position(), s.clubId(), s.played(), s.won(), s.lost(), s.drawn() + s.tied(), s.points());
    }

    private static List<Award> awards(Career career) {
        Map<Integer, LeaguePlayer> names = new HashMap<>();
        career.market().players().forEach(p -> names.put(p.id(), p));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> names.put(p.id(), p)));
        Map<Integer, int[]> totals = new HashMap<>();
        Map<Integer, Integer> clubs = new HashMap<>();
        int bestScore = -1;
        PlayerPerformance bestInnings = null;
        for (FixtureResult result : career.competition().results()) {
            for (PlayerPerformance p : result.performances()) {
                int[] t = totals.computeIfAbsent(p.playerId(), _ -> new int[3]);
                t[0] += p.runs();
                t[1] += p.wickets();
                t[2] += p.runsConceded();
                clubs.put(p.playerId(), p.clubId());
                if (p.highScore() > bestScore) {
                    bestScore = p.highScore();
                    bestInnings = p;
                }
            }
        }
        List<Award> awards = new ArrayList<>();
        top(totals, Comparator.<Map.Entry<Integer, int[]>>comparingInt(e -> e.getValue()[0])
                .thenComparing(Comparator.comparingInt((Map.Entry<Integer, int[]> e) -> e.getKey()).reversed()), 0)
                .ifPresent(e -> awards.add(award("Top run-scorer", e, names, clubs, e.getValue()[0] + " runs")));
        top(totals, Comparator.<Map.Entry<Integer, int[]>>comparingInt(e -> e.getValue()[1])
                .thenComparingInt(e -> -e.getValue()[2])
                .thenComparing(Comparator.comparingInt((Map.Entry<Integer, int[]> e) -> e.getKey()).reversed()), 1)
                .ifPresent(e -> awards.add(award("Top wicket-taker", e, names, clubs, e.getValue()[1] + " wickets")));
        if (bestInnings != null && bestScore > 0) {
            LeaguePlayer player = names.get(bestInnings.playerId());
            awards.add(new Award("Highest score", player == null ? "A player of the past" : player.player().name(),
                    bestInnings.clubId(), bestScore + " runs"));
        }
        return awards;
    }

    private static Optional<Map.Entry<Integer, int[]>> top(Map<Integer, int[]> totals,
                                                          Comparator<Map.Entry<Integer, int[]>> order, int column) {
        return totals.entrySet().stream().filter(e -> e.getValue()[column] > 0).max(order);
    }

    private static Award award(String title, Map.Entry<Integer, int[]> winner, Map<Integer, LeaguePlayer> names,
                               Map<Integer, Integer> clubs, String figure) {
        LeaguePlayer player = names.get(winner.getKey());
        return new Award(title, player == null ? "A player of the past" : player.player().name(),
                clubs.getOrDefault(winner.getKey(), 0), figure);
    }
}
