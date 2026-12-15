package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Pace;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

/**
 * How a bowler gets to the crease and lets go: none of it is modelled by the engine, so it follows from their pace,
 * their arm and where on the crease they bowled from.
 *
 * @param bodyX     how far to the side of the stumps the bowler runs in
 * @param handX     how far to the side of the stumps the ball is let go
 * @param heightM   how high it's let go
 * @param runUpM    how long the run-up is
 * @param releaseMs when the ball is let go, which is how long the run-up takes
 * @param carryM    how far the follow-through carries the bowler down the pitch
 */
record BowlingAction(Pace pace, double bodyX, double handX, double heightM, double runUpM, int releaseMs,
                     double carryM) {

    /** Where the ball is let go, just in front of the bowler's popping crease. */
    static final double RELEASE_Z = -8.7;

    /** How long a follow-through lasts. */
    static final int FOLLOW_THROUGH_MS = 1_200;

    private static final double BESIDE_STUMPS_M = 0.75;
    /** Where a bowler wide of the crease runs in: most of the way out to the return crease, 1.32 m from the middle. */
    private static final double WIDE_OF_STUMPS_M = 1.1;
    private static final double ARM_M = 0.35;

    static BowlingAction of(BowlingAttributes bowling, Angle angle) {
        boolean rightArm = bowling.arm() == BowlingArm.RIGHT;
        boolean over = angle.over();
        // Over the wicket the bowling arm is the one next to the stumps. A right-armer's body is then on the side a
        // bowler calls their left, which is +x, as Footmarks has their follow-through
        double beside = angle.wide() ? WIDE_OF_STUMPS_M : BESIDE_STUMPS_M;
        double bodyX = rightArm == over ? beside : -beside;
        double handX = bodyX + (rightArm ? -ARM_M : ARM_M);
        Pace pace = pace(bowling);
        return switch (pace) {
            case FAST -> new BowlingAction(pace, bodyX, handX, 2.2, 16, 2_600, 4.5);
            case MEDIUM -> new BowlingAction(pace, bodyX, handX, 2.1, 10, 2_000, 3);
            case SPIN -> new BowlingAction(pace, bodyX, handX, 1.95, 4, 1_400, 1.2);
        };
    }

    static Pace pace(BowlingAttributes bowling) {
        return switch (bowling.style()) {
            case FAST, FAST_MEDIUM -> Pace.FAST;
            case MEDIUM_FAST, MEDIUM -> Pace.MEDIUM;
            case FINGER_SPIN, WRIST_SPIN -> Pace.SPIN;
        };
    }

    Vec release() {
        return new Vec(handX, heightM, RELEASE_Z);
    }

    /**
     * @return where the bowler starts their run-up
     */
    Vec mark() {
        return Vec.onGround(bodyX, crease().z() - runUpM);
    }

    /**
     * @return where the bowler is as they let go
     */
    Vec crease() {
        return Vec.onGround(bodyX, RELEASE_Z - 0.2);
    }

    /**
     * @return where the follow-through leaves the bowler, which is off the pitch
     */
    Vec followedThrough() {
        return Vec.onGround(bodyX * 1.8, crease().z() + carryM);
    }
}
