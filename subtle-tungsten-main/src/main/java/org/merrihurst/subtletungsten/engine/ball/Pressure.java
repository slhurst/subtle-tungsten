package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;

/**
 * How much pressure the batting side is under before a ball, worked out from the balls bowled so far rather than
 * drawn, so it never uses up a random number. A run of dot balls builds pressure, and a partnership that has lasted a
 * while relieves it. {@link BallOdds#underPressure} decides what that does to the odds.
 *
 * @param dotBalls         the legal balls in a row, up to this one, off which the side has scored nothing. A wicket
 *                         doesn't end the run, as the new batter walks in to the same pressure
 * @param partnershipBalls the balls the batters at the crease have faced together since the last wicket, not counting
 *                         wides, as in the partnership the match insight shows
 */
public record Pressure(int dotBalls, int partnershipBalls) {
    /**
     * The start of an innings: no dot balls yet, and a partnership that hasn't faced a ball.
     */
    public static final Pressure NONE = new Pressure(0, 0);

    public Pressure {
        if (dotBalls < 0 || partnershipBalls < 0) {
            throw new IllegalArgumentException("dotBalls and partnershipBalls can't be negative");
        }
    }

    /**
     * @param balls every ball of the innings so far, in order
     * @return the pressure for the ball after them
     */
    public static Pressure of(Iterable<BallResult> balls) {
        Pressure pressure = NONE;
        for (BallResult ball : balls) {
            pressure = pressure.after(ball);
        }
        return pressure;
    }

    /**
     * @return the pressure for the ball after {@code ball}. Any run ends a run of dot balls, extras included, as the
     * score has moved; a wide or no-ball always gives away at least one
     */
    public Pressure after(BallResult ball) {
        int dots = ball.runs() > 0 ? 0 : dotBalls + 1;
        int partnership = ball.wicket() ? 0 : partnershipBalls + (ball.faced() ? 1 : 0);
        return new Pressure(dots, partnership);
    }

    /**
     * @return whether the run of dot balls is long enough to make a wicket more likely in this format, as the
     * attribute-based and probability-based calculators judge it
     */
    public boolean building(MatchType matchType) {
        return BallOdds.of(matchType).pressingDotBalls(this) > 0;
    }

    /**
     * @return whether the batters at the crease have been together long enough in this format to be a settled
     * partnership, as the attribute-based and probability-based calculators judge it
     */
    public boolean settledPartnership(MatchType matchType) {
        return BallOdds.of(matchType).settledPartnership(this);
    }
}
