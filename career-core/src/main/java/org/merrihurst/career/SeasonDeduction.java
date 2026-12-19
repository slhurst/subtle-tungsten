package org.merrihurst.career;

import org.merrihurst.career.competition.PointsDeduction;

/**
 * A points deduction and the season whose table it applies to, which is the next one if the club went under in the
 * off-season.
 */
public record SeasonDeduction(int season, PointsDeduction deduction) {
}
