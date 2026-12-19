package org.merrihurst.subtletungsten.league.cricket.history;

import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.random.RandomGenerator;

/**
 * The chances of each way a fixture can end, given the two sides' strengths, which the pre-history draws its results
 * from instead of playing them ball by ball.
 * <p>
 * The numbers are fitted to {@code FixtureSimulator} (see {@code PreHistoryCalibrationTest}, which plays generated sides
 * against each other and checks these odds against what comes out). A side's strength is on the scale of
 * {@code Standard.strength}: how good its players are at what they do, out of 100. Measured over two sides of eleven
 * generated players each, with the strength gap {@code d} and the two sides' mean {@code m}:
 * <ul>
 *   <li>A side at its own ground wins {@value #HOME_SHARE} of the matches with a winner against an equal side, in every
 *   format, as the engine's home edge is tuned to ({@code HomeAdvantageCalibrationTest}). It's added to the logistic
 *   curve below as a fixed shift, so it's worth less, in points of strength, the more a format favours the better
 *   side. At a neutral venue, such as a cup final, there's none.</li>
 *   <li>Of the matches that have a winner, the stronger side's share follows a logistic curve in {@code d}: a four-day
 *   match has a scale of 7 points, a 50-over match 9 and a T20 10. A gap of 8 points, about a division, wins a
 *   four-day match two times in three, and a T20 or a 50-over match not much less often.</li>
 *   <li>A four-day match is drawn about 41% of the time between two sides of strength 55, falling away as the gap
 *   grows: {@code (0.48 - 0.0068 (m - 45)) exp(-|d| / 40)}. That was refitted at {@code m = 55} only, from 180
 *   fixtures at each gap, which drew 38-44%, 36-37% and 22-23% at gaps of 0, 8 and 16 (once the old fit's 19% had
 *   drifted well away from what the simulator plays); the slope in {@code m} is the earlier fit's.</li>
 *   <li>Limited-overs matches tie less than 1% of the time, and the weather costs 3% of them a result and
 *   another 2% to abandonment.</li>
 * </ul>
 * The engine has no three-day match. In the three-day era draws are made 1.7 times as likely, an assumption, not a
 * measurement.
 *
 * @param homeWin the chance of each outcome; the six sum to one
 */
record ResultOdds(double homeWin, double awayWin, double tie, double draw, double noResult, double abandoned) {

    static final double FOUR_DAY_SCALE = 7;
    static final double ONE_DAY_SCALE = 9;
    static final double T20_SCALE = 10;
    static final double THREE_DAY_DRAWS = 1.7;
    static final double HOME_SHARE = MatchMinds.HOME_SHARE;
    private static final double HOME_SHIFT = Math.log(HOME_SHARE / (1 - HOME_SHARE));
    private static final double DRAW_AT_45 = 0.48;
    private static final double DRAW_SLOPE = 0.0068;
    private static final double DRAW_FALLOFF = 40;
    private static final double MOST_DRAWS = 0.85;

    /**
     * @param threeDay whether a long match is of the three-day era
     * @param neutral  whether neither side is at home, as in a cup final
     */
    static ResultOdds of(CompetitionFormat format, double home, double away, boolean threeDay, boolean neutral) {
        double gap = home - away;
        double tie;
        double draw = 0;
        double noResult;
        double abandoned;
        double scale;
        switch (format) {
            case FOUR_DAY -> {
                tie = 0.003;
                noResult = 0;
                abandoned = 0.005;
                scale = FOUR_DAY_SCALE;
                double mean = (home + away) / 2;
                draw = Math.clamp(DRAW_AT_45 - DRAW_SLOPE * (mean - 45), 0.05, 0.6) * Math.exp(-Math.abs(gap) / DRAW_FALLOFF);
                draw = Math.min(MOST_DRAWS, threeDay ? draw * THREE_DAY_DRAWS : draw);
            }
            case ONE_DAY -> {
                tie = 0.007;
                noResult = 0.03;
                abandoned = 0.02;
                scale = ONE_DAY_SCALE;
            }
            case T20 -> {
                tie = 0.007;
                noResult = 0.03;
                abandoned = 0.02;
                scale = T20_SCALE;
            }
            default -> throw new IllegalArgumentException("No odds for " + format);
        }
        double decisive = 1 - tie - draw - noResult - abandoned;
        double homeShare = homeShare(gap / scale, neutral);
        return new ResultOdds(decisive * homeShare, decisive * (1 - homeShare), tie, draw, noResult, abandoned);
    }

    /**
     * @return the chance that the home side wins a tie that has to have a winner, which is the share of decisive
     * results it would take
     */
    static double homeShare(CompetitionFormat format, double home, double away, boolean neutral) {
        double scale = switch (format) {
            case FOUR_DAY -> FOUR_DAY_SCALE;
            case ONE_DAY -> ONE_DAY_SCALE;
            case T20 -> T20_SCALE;
        };
        return homeShare((home - away) / scale, neutral);
    }

    private static double homeShare(double scaledGap, boolean neutral) {
        return 1 / (1 + Math.exp(-scaledGap - (neutral ? 0 : HOME_SHIFT)));
    }

    Outcome draw(RandomGenerator random) {
        double roll = random.nextDouble();
        if ((roll -= homeWin) < 0) {
            return Outcome.HOME_WIN;
        }
        if ((roll -= awayWin) < 0) {
            return Outcome.AWAY_WIN;
        }
        if ((roll -= draw) < 0) {
            return Outcome.DRAW;
        }
        if ((roll -= tie) < 0) {
            return Outcome.TIE;
        }
        return (roll - noResult) < 0 ? Outcome.NO_RESULT : Outcome.ABANDONED;
    }
}
