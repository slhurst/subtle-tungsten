package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.pitch.Variation;

/**
 * What kinds of ball a bowler's last {@value #REMEMBERED} have been, oldest forgotten first. Both sides have seen them:
 * a bowler who has bowled a variation often of late holds it back, and a batter has learnt to look for it.
 * <p>
 * It's counted from the scorecard, so it's rebuilt with the minds and never saved. The kinds are packed into one number,
 * as one of these is made for every ball bowled.
 *
 * @param packed four bits for each ball, the latest lowest
 */
public record RecentBalls(long packed) {

    /** About a spell's last two overs, which is as far back as a batter goes by. */
    public static final int REMEMBERED = 12;

    /** Nothing but stock balls, or nothing yet. */
    public static final RecentBalls NONE = new RecentBalls(0);

    private static final int BITS = 4;
    private static final long ONE = (1L << BITS) - 1;
    private static final long ALL = (1L << BITS * REMEMBERED) - 1;

    /**
     * @return these with a ball added. One whose path wasn't modelled is a stock ball, as every one of those is
     */
    public RecentBalls after(BallResult ball) {
        return after(ball.trajectory() == null ? Variation.Kind.STOCK : ball.trajectory().variation().kind());
    }

    public RecentBalls after(Variation.Kind kind) {
        long next = (packed << BITS | kind.ordinal()) & ALL;
        return next == packed ? this : new RecentBalls(next);
    }

    /**
     * @return how many of them were of a kind
     */
    public int count(Variation.Kind kind) {
        int count = 0;
        // Stops at the oldest variation, as only stock balls are left beyond it
        for (long left = packed; left != 0; left >>>= BITS) {
            if ((left & ONE) == kind.ordinal()) {
                count++;
            }
        }
        return count;
    }
}
