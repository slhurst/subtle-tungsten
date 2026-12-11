package org.merrihurst.subtletungsten.league.competition;

import java.util.Objects;

/**
 * Points taken off a club in one season's table.
 *
 * @param reason why, for display
 */
public record PointsDeduction(int clubId, int points, String reason) {
    /** What going into administration costs: one four-day win. */
    public static final int ADMINISTRATION = 12;

    public PointsDeduction {
        Objects.requireNonNull(reason, "reason");
        if (points < 0) {
            throw new IllegalArgumentException("A deduction can't add points: " + points);
        }
    }

    public static PointsDeduction administration(int clubId) {
        return new PointsDeduction(clubId, ADMINISTRATION, "Administration");
    }
}
