package org.merrihurst.subtletungsten.model;

import java.util.List;

/**
 * The free hit: in limited-overs cricket, the delivery after a no-ball can only get the batter out by a run out (or
 * the other ways that have nothing to do with the ball, which the engine leaves out), so the batter swings freely at
 * it. A wide or another no-ball in its place is bowled again and the free hit carries on to the next delivery, so it
 * lasts until a legal ball has been bowled. A no-ball is always bowled again, so a free hit never carries over into
 * the next over.
 * <p>
 * It's worked out from the over's balls alone, so nothing about it needs saving, and the engine and the commentary
 * agree on which balls were free hits.
 */
public final class FreeHit {

    private FreeHit() {
    }

    /**
     * @param overSoFar the deliveries of the over before the one in question, wides and no-balls included
     * @return whether the next delivery is a free hit: the format is limited-overs, and the latest of these that wasn't
     * a wide was a no-ball
     */
    public static boolean isNext(MatchType type, List<BallResult> overSoFar) {
        if (type.isMultiDay()) {
            return false;
        }
        for (int i = overSoFar.size() - 1; i >= 0; i--) {
            Extra extra = overSoFar.get(i).extra();
            if (extra != Extra.WIDE) {
                return extra == Extra.NO_BALL;
            }
        }
        return false;
    }
}
