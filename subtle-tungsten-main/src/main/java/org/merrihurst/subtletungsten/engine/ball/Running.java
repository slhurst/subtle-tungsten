package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.players.BattingAttributes;

/**
 * How well a pair run between the wickets, which decides how often the striker is run out and how many 2s and 3s they
 * take.
 */
final class Running {
    /**
     * How far a pair's running (the average of how far each batter's is from their overall rating) must be from level
     * to change how often they're run out, and how many twos and threes they take, by the usual amount: 10 points above
     * means a fifth fewer run outs and a fifth more of the scoring shots' share going for 2 or 3, and 10 below the
     * reverse.
     */
    static final double RUNNING_POINTS_PER_USUAL_RATE = 50;

    private Running() {
    }

    /**
     * How many times as often as usual the striker is run out, running with this partner. It's 1 when the pair's
     * {@link #runningGap running} is level, falls by a fiftieth for each point above and rises by as much for each point
     * below, between a quarter and twice as often.
     */
    static double runOutRisk(BattingAttributes striker, BattingAttributes nonStriker) {
        return runOutRisk(striker, nonStriker, 0);
    }

    /**
     * As {@link #runOutRisk(BattingAttributes, BattingAttributes)}, against a side whose arms are {@code arm} points
     * stronger than its speed (see {@link Delivery#arm()}), which counts as much against the pair as a point of their
     * running counts for them. A side whose arms are as its speed leaves the risk exactly as it was.
     */
    static double runOutRisk(BattingAttributes striker, BattingAttributes nonStriker, double arm) {
        return Math.clamp(1 - (runningGap(striker, nonStriker) - arm) / RUNNING_POINTS_PER_USUAL_RATE, 0.25, 2);
    }

    /**
     * How many times their usual share of the scoring shots a striker running with this partner takes 2 or 3 off, at
     * the expense of singles: the mirror image of {@link #runOutRisk}.
     */
    static double running(BattingAttributes striker, BattingAttributes nonStriker) {
        return running(striker, nonStriker, 0);
    }

    /**
     * As {@link #running(BattingAttributes, BattingAttributes)}, against a side whose arms are {@code arm} points
     * stronger than its speed: a strong arm deters the second run. A side whose arms are as its speed leaves it exactly
     * as it was.
     */
    static double running(BattingAttributes striker, BattingAttributes nonStriker, double arm) {
        return Math.clamp(1 + (runningGap(striker, nonStriker) - arm) / RUNNING_POINTS_PER_USUAL_RATE, 0.25, 2);
    }

    /**
     * A run needs both batters, so the pair's running is the average of how far each one's is above their overall
     * rating: a quick partner makes up for a slow batter.
     */
    private static double runningGap(BattingAttributes striker, BattingAttributes nonStriker) {
        return (striker.runningAbility() - striker.overallRating()
                + nonStriker.runningAbility() - nonStriker.overallRating()) / 2.0;
    }
}
