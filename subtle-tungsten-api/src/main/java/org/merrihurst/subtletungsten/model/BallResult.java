package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

/**
 * What happened off one delivery, including a wide or no-ball that has to be bowled again.
 *
 * @param runs       every run the batting side scored off the delivery, extras included, so it adds straight onto
 *                   the total
 * @param batter     the batter on strike, who is the one out if there's a wicket
 * @param wicketType how the batter was out, or {@code null} if {@code wicket} is false
 * @param fielder    the fielder involved in the dismissal (catch, stumping or run out), or {@code null} if there wasn't one
 * @param extra      the kind of extra the runs were, or {@code null} if they were all off the bat. For a no-ball, any
 *                   runs beyond the one-run penalty are the batter's
 */
public record BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder, Extra extra) {

    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType) {
        this(runs, wicket, batter, wicketType, null, null);
    }

    /**
     * A delivery that ended in an extra and no wicket.
     *
     * @param runs every run scored, including the penalty for a wide or no-ball, and for a no-ball the batter's runs
     */
    public static BallResult extra(Extra extra, int runs, Player batter) {
        if (extra.rebowled() && runs < 1) {
            throw new IllegalArgumentException("A " + extra + " always costs at least the one-run penalty");
        }
        return new BallResult(runs, false, batter, null, null, extra);
    }

    public BallResult withFielder(Player fielder) {
        return new BallResult(runs, wicket, batter, wicketType, fielder, extra);
    }

    /**
     * @return whether the delivery counts as one of the over's six, so isn't a wide or a no-ball
     */
    public boolean isLegal() {
        return extra == null || !extra.rebowled();
    }

    /**
     * @return whether it counts towards the balls the batter has faced, which every delivery but a wide does
     */
    public boolean faced() {
        return extra != Extra.WIDE;
    }

    /**
     * @return the runs credited to the batter: all of them off the bat, those beyond the penalty off a no-ball, and
     * none from a wide, bye or leg-bye
     */
    public int batterRuns() {
        if (extra == null) {
            return runs;
        }
        return extra == Extra.NO_BALL ? runs - 1 : 0;
    }

    /**
     * @return the runs that weren't the batter's, and so go down as extras
     */
    public int extraRuns() {
        return runs - batterRuns();
    }

    /**
     * @return the runs charged to the bowler: everything but byes and leg-byes, which aren't the bowler's fault
     */
    public int bowlerRuns() {
        return extra == null || extra.rebowled() ? runs : 0;
    }

    /**
     * @return the runs the batters ran, or scored as a boundary, leaving out the penalty for a wide or no-ball; when
     * odd, the batters have changed ends
     */
    public int runsRun() {
        return extra != null && extra.rebowled() ? runs - 1 : runs;
    }
}
