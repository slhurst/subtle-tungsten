package org.merrihurst.subtletungsten.engine.moment;

import java.util.ArrayList;
import java.util.List;

/**
 * What a ball must go past for it to break a record. A bar of 0 is one there's nothing to break, so a match outside a
 * career, or the first of its kind in one, breaks none.
 *
 * @param score        the highest score, which a batter goes past
 * @param wickets      the wickets of the best figures, which a bowler betters with more, or with as many for fewer
 *                     than {@code runs}
 * @param runs         the runs conceded for them
 * @param partnerships the highest partnership for each wicket, from the first
 * @param total        the highest total
 */
public record RecordBars(int score, int wickets, int runs, List<Integer> partnerships, int total) {

    public static final RecordBars NONE = new RecordBars(0, 0, 0, List.of(), 0);

    public RecordBars {
        partnerships = List.copyOf(partnerships);
    }

    boolean scoreBroken(int before, int after) {
        return passed(score, before, after);
    }

    boolean totalBroken(int before, int after) {
        return passed(total, before, after);
    }

    boolean partnershipBroken(int wicket, int before, int after) {
        return passed(partnership(wicket), before, after);
    }

    /**
     * @return whether the wicket that has just given a bowler these figures took them past the best. One after that
     * adds to a record already broken
     */
    boolean figuresBroken(int taken, int conceded) {
        return wickets > 0 && (taken == wickets + 1 || taken == wickets && conceded < runs);
    }

    /**
     * @return these bars, with any that these figures from the same match go past moved up to them
     */
    RecordBars raisedBy(int newScore, int taken, int conceded, int wicket, int partnershipRuns, int newTotal) {
        boolean figures = wickets > 0 && (taken > wickets || taken == wickets && conceded < runs);
        List<Integer> stands = new ArrayList<>(partnerships);
        if (partnership(wicket) > 0 && partnershipRuns > partnership(wicket)) {
            stands.set(wicket - 1, partnershipRuns);
        }
        return new RecordBars(score > 0 ? Math.max(score, newScore) : 0, figures ? taken : wickets,
                figures ? conceded : runs, stands, total > 0 ? Math.max(total, newTotal) : 0);
    }

    private int partnership(int wicket) {
        return wicket <= partnerships.size() ? partnerships.get(wicket - 1) : 0;
    }

    private static boolean passed(int bar, int before, int after) {
        return bar > 0 && before <= bar && after > bar;
    }
}
