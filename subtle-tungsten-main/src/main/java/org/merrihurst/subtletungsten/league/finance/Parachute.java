package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;

/**
 * The payments that soften a club's fall from the County Championship, for two seasons. They stop if it goes straight
 * back.
 *
 * @param relegatedAfter the season at the end of which it went down
 */
public record Parachute(int relegatedAfter) {
    static final long FIRST_SEASON = 3_000_000;
    static final long SECOND_SEASON = 1_500_000;

    /**
     * @return the year's payment, or 0
     */
    public long annual(int season, Division division) {
        if (division == Division.ONE) {
            return 0;
        }
        int seasonsDown = season - relegatedAfter;
        return seasonsDown == 1 ? FIRST_SEASON : seasonsDown == 2 ? SECOND_SEASON : 0;
    }
}
