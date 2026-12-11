package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.PointsDeduction;

/**
 * A points deduction and the season whose table it applies to, which is the next one if the club went under in the
 * off-season.
 */
public record SeasonDeduction(int season, PointsDeduction deduction) {
}
