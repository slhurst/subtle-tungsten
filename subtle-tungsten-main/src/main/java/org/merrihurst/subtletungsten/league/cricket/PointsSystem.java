package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.competition.PointsRule;
import org.merrihurst.career.model.Classification;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.subtletungsten.league.cricket.rules.SeasonRules;

import java.util.Objects;

/**
 * What each result is worth in the table: cricket's {@link PointsRule}, which pays by how a match ended and its
 * format. The values are a record so that the points balance can be tuned.
 */
public record PointsSystem(FormatPoints fourDay, FormatPoints oneDay, FormatPoints t20) implements PointsRule {

    /**
     * @param draw      for a multi-day match that was played but not won
     * @param washedOut for no result, or a match abandoned without a ball bowled
     */
    public record FormatPoints(int win, int tie, int draw, int washedOut) {
    }

    public static final PointsSystem STANDARD = new PointsSystem(new FormatPoints(12, 6, 4, 2),
            new FormatPoints(6, 3, 0, 3), new FormatPoints(5, 3, 0, 2));

    public PointsSystem {
        Objects.requireNonNull(fourDay, "fourDay");
        Objects.requireNonNull(oneDay, "oneDay");
        Objects.requireNonNull(t20, "t20");
    }

    /**
     * These points, with a draw worth what the League's rules for the career's season say.
     */
    @Override
    public PointsRule forSeason(Career career) {
        return SeasonRules.of(career).points(this);
    }

    public FormatPoints of(CompetitionFormat format) {
        return CricketFormats.pick(format, fourDay, oneDay, t20);
    }

    @Override
    public int most(Fixture event) {
        return of(event.format()).win();
    }

    @Override
    public int points(Fixture event, Classification finish, int entrant) {
        if (!finish.includes(entrant)) {
            return 0;
        }
        FormatPoints worth = of(event.format());
        return switch (finish.status()) {
            case FINISHED -> finish.won(entrant) ? worth.win() : finish.lost(entrant) ? 0 : worth.tie();
            // Started but not finished: a draw in a multi-day match, and no result in any other
            case UNFINISHED -> event.format().canBeDrawn() ? worth.draw() : worth.washedOut();
            case NOT_STARTED -> worth.washedOut();
        };
    }
}
