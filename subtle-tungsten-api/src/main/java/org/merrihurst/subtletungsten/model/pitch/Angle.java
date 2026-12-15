package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;

/**
 * Which side of the stumps a bowler delivers from, and how far from them on the crease. The side decides which side of
 * the pitch their follow-through scuffs, and so where the rough is that bowlers from the other end can aim at. Close to
 * the stumps is the usual way to bowl, so the two plain constants are close; going wide of the crease sends the ball
 * in at more of an angle.
 * <p>
 * The width is a constant of its own rather than a separate component of {@link Trajectory}, so that a saved ball keeps
 * it without a change to the saved format: the plain constants are the ones every ball was saved with before.
 */
public enum Angle {
    OVER_THE_WICKET(true, false),
    ROUND_THE_WICKET(false, false),
    WIDE_OVER_THE_WICKET(true, true),
    WIDE_ROUND_THE_WICKET(false, true);

    private final boolean over;
    private final boolean wide;

    Angle(boolean over, boolean wide) {
        this.over = over;
        this.wide = wide;
    }

    /**
     * @return the angle from this side of the stumps, close to them or wide of the crease
     */
    public static Angle of(boolean over, boolean wide) {
        if (over) {
            return wide ? WIDE_OVER_THE_WICKET : OVER_THE_WICKET;
        }
        return wide ? WIDE_ROUND_THE_WICKET : ROUND_THE_WICKET;
    }

    /**
     * @return whether the bowling arm is the one next to the stumps
     */
    public boolean over() {
        return over;
    }

    /**
     * @return whether the bowler delivers from wide of the crease rather than close to the stumps
     */
    public boolean wide() {
        return wide;
    }

    /**
     * Over the wicket, a right-armer lets go from their left, which is a right-hander's off side, so the ball comes in
     * at the batter's pads; round the wicket it comes from the leg side and goes across them. A left-armer is the
     * other way round, and so is a left-hander.
     *
     * @return whether a ball from here comes in at the batter from their off side, rather than across them from their
     * leg side
     */
    public boolean comesIn(BowlingArm arm, BattingHand hand) {
        boolean fromTheirLeft = (arm == BowlingArm.RIGHT) == over;
        return fromTheirLeft == (hand == BattingHand.RIGHT);
    }
}
