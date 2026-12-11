package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.Objects;

/**
 * What each result is worth in the table. The values are a record so that the points balance can be tuned.
 */
public record PointsSystem(FormatPoints fourDay, FormatPoints oneDay, FormatPoints t20) {

    /**
     * @param draw      for a multi-day match that was played but not won
     * @param washedOut for no result, or a match abandoned without a ball bowled
     */
    public record FormatPoints(int win, int tie, int draw, int washedOut) {
    }

    public static final PointsSystem STANDARD = new PointsSystem(new FormatPoints(12, 6, 4, 2),
            new FormatPoints(6, 3, 0, 3), new FormatPoints(4, 2, 0, 2));

    public PointsSystem {
        Objects.requireNonNull(fourDay, "fourDay");
        Objects.requireNonNull(oneDay, "oneDay");
        Objects.requireNonNull(t20, "t20");
    }

    public FormatPoints of(CompetitionFormat format) {
        return switch (format) {
            case FOUR_DAY -> fourDay;
            case ONE_DAY -> oneDay;
            case T20 -> t20;
        };
    }
}
