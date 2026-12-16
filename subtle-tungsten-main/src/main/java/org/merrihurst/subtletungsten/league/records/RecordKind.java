package org.merrihurst.subtletungsten.league.records;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

/**
 * What a career keeps the best of. A record is only made news of once it's worth it (its {@link #floor}), or the first
 * weeks of a career would be nothing but records.
 */
public enum RecordKind {
    HIGHEST_SCORE(150, 100, 80),
    /** Counted in wickets, and between equal wickets the fewer runs is the better. */
    BEST_FIGURES(7, 6, 5),
    PARTNERSHIP(150, 100, 80),
    HIGHEST_TOTAL(450, 300, 200),
    /** The most runs made to win a match batting last, kept for each ground. */
    HIGHEST_CHASE(250, 220, 160);

    private final int fourDay;
    private final int oneDay;
    private final int t20;

    RecordKind(int fourDay, int oneDay, int t20) {
        this.fourDay = fourDay;
        this.oneDay = oneDay;
        this.t20 = t20;
    }

    public int floor(CompetitionFormat format) {
        return switch (format) {
            case FOUR_DAY -> fourDay;
            case ONE_DAY -> oneDay;
            case T20 -> t20;
        };
    }
}
