package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.List;

/**
 * How much pressure the batting side is under before a ball, worked out from the balls bowled so far rather than
 * drawn, so it never uses up a random number. A run of dot balls builds pressure, and a partnership that has lasted a
 * while relieves it. {@link PressureOdds#underPressure} decides what that does to the odds.
 *
 * @param dotBalls         the legal balls in a row, up to this one, off which the side has scored nothing. A wicket
 *                         doesn't end the run, as the new batter walks in to the same pressure
 * @param partnershipBalls the balls the batters at the crease have faced together since the last wicket, not counting
 *                         wides, as in the partnership the match insight shows
 * @param nerves           how much more likely the occasion makes the batter to get out, as a share of the usual
 *                         chance: a derby weighs on a player who has been at the club a long time and feels it. It's
 *                         the batter's own, where the rest is the side's, and the balls don't change it. 0 for an
 *                         ordinary match, which changes nothing
 * @param quickWickets     how many wickets have fallen in quick succession, each within {@link #QUICK_BALLS} balls of
 *                         the one before, while the partnership since the last of them is still that young: 2 or more
 *                         is a collapse, which unsettles the batters (see {@link PressureOdds#inACollapse}). It goes back
 *                         to 0 once the new pair have faced {@link #QUICK_BALLS} together
 */
public record Pressure(int dotBalls, int partnershipBalls, double nerves, int quickWickets) {
    /**
     * How many balls, not counting wides, make the wickets either side of them quick ones, and how long a new pair
     * takes to steady a collapse: about three overs, which is how quickly the wickets of a real collapse fall.
     */
    public static final int QUICK_BALLS = 18;

    /**
     * The start of an innings: no dot balls yet, and a partnership that hasn't faced a ball.
     */
    public static final Pressure NONE = new Pressure(0, 0);

    public Pressure {
        if (dotBalls < 0 || partnershipBalls < 0 || nerves < 0 || quickWickets < 0) {
            throw new IllegalArgumentException("dotBalls, partnershipBalls, nerves and quickWickets can't be negative");
        }
    }

    /**
     * The pressure of a match with no wickets in quick succession.
     */
    public Pressure(int dotBalls, int partnershipBalls, double nerves) {
        this(dotBalls, partnershipBalls, nerves, 0);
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
        return newNerves == nerves ? this : new Pressure(dotBalls, partnershipBalls, newNerves, quickWickets);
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
        // Once the last wicket is found, the wickets before it are counted back for as long as each fell quickly after
        // the one before, as after() counts them forward, but only if the partnership since is still young
        int quick = 0;
        int gap = 0;
        boolean quickDone = false;
        for (int o = overs.size() - 1; o >= 0 && !(runSeen && wicketSeen && quickDone); o--) {
            List<BallResult> balls = overs.get(o).ballResults();
            for (int b = balls.size() - 1; b >= 0 && !(runSeen && wicketSeen && quickDone); b--) {
                BallResult ball = balls.get(b);
                // As after(): any run ends the dot balls, so the ball it came off isn't one, and the ball a wicket
                // falls to isn't the new pair's, so each is looked for before it is counted
                runSeen |= ball.runs() > 0;
                dots += runSeen ? 0 : 1;
                if (wicketSeen && !quickDone) {
                    if (ball.wicket()) {
                        quick++;
                        gap = 0;
                    } else {
                        gap += ball.faced() ? 1 : 0;
                        quickDone = gap >= QUICK_BALLS;
                    }
                }
                if (!wicketSeen && ball.wicket()) {
                    wicketSeen = true;
                    quick = 1;
                    quickDone = partnership >= QUICK_BALLS;
                }
                partnership += !wicketSeen && ball.faced() ? 1 : 0;
                // A partnership this long has steadied any collapse, so there's nothing before it to count
                quickDone |= !wicketSeen && partnership >= QUICK_BALLS;
            }
        }
        return new Pressure(dots, partnership, 0, partnership >= QUICK_BALLS ? 0 : quick);
    }

    /**
     * As {@link #afterOvers}{@code (overs).quickWickets()}, for whoever needs only that. It stops reading back as soon
     * as the answer is known, so a long partnership, which {@link #afterOvers} reads to its start to count, is read
     * back only {@link #QUICK_BALLS} balls.
     */
    public static int quickWicketsAfter(List<Over> overs) {
        int partnership = 0;
        boolean wicketSeen = false;
        int quick = 0;
        int gap = 0;
        for (int o = overs.size() - 1; o >= 0; o--) {
            List<BallResult> balls = overs.get(o).ballResults();
            for (int b = balls.size() - 1; b >= 0; b--) {
                BallResult ball = balls.get(b);
                if (wicketSeen) {
                    if (ball.wicket()) {
                        quick++;
                        gap = 0;
                    } else {
                        gap += ball.faced() ? 1 : 0;
                        if (gap >= QUICK_BALLS) {
                            return quick;
                        }
                    }
                } else if (ball.wicket()) {
                    wicketSeen = true;
                    quick = 1;
                } else {
                    partnership += ball.faced() ? 1 : 0;
                    // A partnership this long has steadied any collapse
                    if (partnership >= QUICK_BALLS) {
                        return 0;
                    }
                }
            }
        }
        return quick;
    }

    /**
     * @return the pressure for the ball after {@code ball}. Any run ends a run of dot balls, extras included, as the
     * score has moved; a wide or no-ball always gives away at least one
     */
    public Pressure after(BallResult ball) {
        int dots = ball.runs() > 0 ? 0 : dotBalls + 1;
        if (ball.wicket()) {
            // A wicket in quick succession adds to the ones before it; any other starts a new count
            return new Pressure(dots, 0, nerves, quickWickets > 0 ? quickWickets + 1 : 1);
        }
        int partnership = partnershipBalls + (ball.faced() ? 1 : 0);
        return new Pressure(dots, partnership, nerves, partnership >= QUICK_BALLS ? 0 : quickWickets);
    }

    /**
     * @return whether the run of dot balls is long enough to make a wicket more likely in this format, as the
     * attribute-based and probability-based calculators judge it
     */
    public boolean building(MatchType matchType) {
        return BallOdds.of(matchType).pressureOdds().pressingDotBalls(this) > 0;
    }

    /**
     * @return whether the batters at the crease have been together long enough in this format to be a settled
     * partnership, as the attribute-based and probability-based calculators judge it
     */
    public boolean settledPartnership(MatchType matchType) {
        return BallOdds.of(matchType).pressureOdds().settledPartnership(this);
    }
}
