package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The best batting and bowling in one or more innings. A player's innings are counted together, so in a Test the side's
 * best is whoever did most across both.
 *
 * @param batters the leading run scorers, best first
 * @param bowlers the leading wicket takers, best first
 */
public record TopPerformers(List<Performance> batters, List<Performance> bowlers) {

    static final int MOST_LISTED = 3;

    /**
     * @param figures the player's figures in each innings, e.g. {@code 45 (30) & 12* (8)} or {@code 3/24 (4 ov)}
     */
    public record Performance(String name, String team, String figures) {
    }

    private record Player(String name, String team) {
    }

    /**
     * What a player has done, added up for ranking, with each innings' figures kept for display.
     */
    private static final class Tally {
        private int runs;
        private int balls;
        private int wickets;
        private final List<String> figures = new ArrayList<>();
    }

    public static TopPerformers of(List<Scorecard> innings) {
        Map<Player, Tally> batting = new LinkedHashMap<>();
        Map<Player, Tally> bowling = new LinkedHashMap<>();
        for (Scorecard card : innings) {
            for (Scorecard.Batter batter : card.batters()) {
                Tally tally = batting.computeIfAbsent(new Player(batter.name(), card.battingTeamName()), _ -> new Tally());
                tally.runs += batter.runs();
                tally.balls += batter.balls();
                boolean notOut = batter.dismissal().isEmpty() || batter.dismissal().equals("not out");
                tally.figures.add(batter.runs() + (notOut ? "*" : "") + " (" + batter.balls() + ")");
            }
            for (Scorecard.Bowler bowler : card.bowlers()) {
                Tally tally = bowling.computeIfAbsent(new Player(bowler.name(), card.bowlingTeamName()), _ -> new Tally());
                tally.wickets += bowler.wickets();
                tally.runs += bowler.runs();
                tally.figures.add(bowler.wickets() + "/" + bowler.runs() + " (" + bowler.overs() + " ov)");
            }
        }
        // Between equal scores the quicker one is better, and between equal wickets the cheaper
        Comparator<Tally> mostRuns = Comparator.<Tally>comparingInt(t -> -t.runs).thenComparingInt(t -> t.balls);
        Comparator<Tally> mostWickets = Comparator.<Tally>comparingInt(t -> -t.wickets).thenComparingInt(t -> t.runs);
        return new TopPerformers(best(batting, t -> t.runs, mostRuns), best(bowling, t -> t.wickets, mostWickets));
    }

    /**
     * @param score what a player must have some of to be listed at all
     */
    private static List<Performance> best(Map<Player, Tally> tallies, Function<Tally, Integer> score,
                                          Comparator<Tally> order) {
        return tallies.entrySet().stream()
                .filter(e -> score.apply(e.getValue()) > 0)
                .sorted(Map.Entry.comparingByValue(order))
                .limit(MOST_LISTED)
                .map(e -> new Performance(e.getKey().name(), e.getKey().team(), String.join(" & ", e.getValue().figures)))
                .toList();
    }
}
