package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.List;

/**
 * How much pressure the batting side is under before a ball, worked out from the balls bowled so far rather than
 * drawn, so it never uses up a random number. A run of dot balls builds pressure, and a partnership that has lasted a
 * while relieves it. {@link BallOdds#underPressure} decides what that does to the odds.
 *
 * @param dotBalls         the legal balls in a row, up to this one, off which the side has scored nothing. A wicket
 *                         doesn't end the run, as the new batter walks in to the same pressure
 * @param partnershipBalls the balls the batters at the crease have faced together since the last wicket, not counting
 *                         wides, as in the partnership the match insight shows
 * @param nerves           how much more likely the occasion makes the batter to get out, as a share of the usual
 *                         chance: a derby weighs on a player who has been at the club a long time and feels it. It's
 *                         the batter's own, where the rest is the side's, and the balls don't change it. 0 for an
 *                         ordinary match, which changes nothing
 */
public record Pressure(int dotBalls, int partnershipBalls, double nerves) {
    /**
     * The start of an innings: no dot balls yet, and a partnership that hasn't faced a ball.
     */
    public static final Pressure NONE = new Pressure(0, 0);

    public Pressure {
        if (dotBalls < 0 || partnershipBalls < 0 || nerves < 0) {
            throw new IllegalArgumentException("dotBalls, partnershipBalls and nerves can't be negative");
        }
    }

    /**
     * The pressure of an ordinary match, which only the balls bowled make.
     */
    public Pressure(int dotBalls, int partnershipBalls) {
        this(dotBalls, partnershipBalls, 0);
    }

    /**
     * @return this pressure as a batter with these nerves feels it
     */
    public Pressure feeling(double newNerves) {
        return newNerves == nerves ? this : new Pressure(dotBalls, partnershipBalls, newNerves);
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
     * As {@link #of}, for whoever has the innings as its overs and asks every over. Only the balls since the last run
     * and the last wicket count, so they're read back from the end, and not all of them from the start.
     *
     * @param overs the overs of the innings so far, in order
     * @return the pressure for the ball after them, which is the side's, without any batter's nerves: a mind adds
     * its own ({@code PlayerMind.settle})
     */
    public static Pressure afterOvers(List<Over> overs) {
        int dots = 0;
        int partnership = 0;
        boolean runSeen = false;
        boolean wicketSeen = false;
        for (int o = overs.size() - 1; o >= 0 && !(runSeen && wicketSeen); o--) {
            List<BallResult> balls = overs.get(o).ballResults();
            for (int b = balls.size() - 1; b >= 0 && !(runSeen && wicketSeen); b--) {
                BallResult ball = balls.get(b);
                // As after(): any run ends the dot balls, so the ball it came off isn't one, and the ball a wicket
                // falls to isn't the new pair's, so each is looked for before it is counted
                runSeen |= ball.runs() > 0;
                dots += runSeen ? 0 : 1;
                wicketSeen |= ball.wicket();
                partnership += !wicketSeen && ball.faced() ? 1 : 0;
            }
        }
        return new Pressure(dots, partnership);
    }

    /**
     * @return the pressure for the ball after {@code ball}. Any run ends a run of dot balls, extras included, as the
     * score has moved; a wide or no-ball always gives away at least one
     */
    public Pressure after(BallResult ball) {
        int dots = ball.runs() > 0 ? 0 : dotBalls + 1;
        int partnership = ball.wicket() ? 0 : partnershipBalls + (ball.faced() ? 1 : 0);
        return new Pressure(dots, partnership, nerves);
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
