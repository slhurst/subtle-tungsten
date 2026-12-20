package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.BowlerAction;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.BowlerStyle;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Pace;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

/**
 * How a bowler gets to the crease and lets go: none of it is modelled by the engine, so it follows from their pace,
 * their arm and where on the crease they bowled from, and how it looks is the bowler's own (see {@link #look}).
 *
 * @param bodyX     how far to the side of the stumps the bowler runs in
 * @param handX     how far to the side of the stumps the ball is let go
 * @param heightM   how high it's let go
 * @param runUpM    how long the run-up is
 * @param releaseMs when the ball is let go, which is how long the run-up takes
 * @param carryM    how far the follow-through carries the bowler down the pitch
 * @param look      how the action looks, which sets where the hand is as the ball goes
 */
record BowlingAction(Pace pace, double bodyX, double handX, double heightM, double runUpM, int releaseMs,
                     double carryM, BowlerAction look) {

    /** Where the ball is let go, just in front of the bowler's popping crease. */
    static final double RELEASE_Z = -8.7;

    /** How long a follow-through lasts. */
    static final int FOLLOW_THROUGH_MS = 1_200;

    private static final double BESIDE_STUMPS_M = 0.75;
    /** Where a bowler wide of the crease runs in: most of the way out to the return crease, 1.32 m from the middle. */
    private static final double WIDE_OF_STUMPS_M = 1.1;
    private static final double ARM_M = 0.35;
    /**
     * How far the hand is from the shoulder with the arm straight, as the stage draws a figure: {@code BODY.upperArm
     * + BODY.forearm} in {@code figures.js}, which must change with it or the hand won't meet the ball.
     */
    private static final double ARM_LENGTH_M = 0.56;
    /** How high the stage's figure lets the ball go, braced at the crease with the arm upright. */
    private static final double HIGHEST_RELEASE_M = 1.95;
    /** How much smaller the stage draws a woman. */
    private static final double WOMANS_SIZE = 0.93;

    static BowlingAction of(BowlingAttributes bowling, Angle angle, String bowler, Category category) {
        boolean rightArm = bowling.arm() == BowlingArm.RIGHT;
        boolean over = angle.over();
        BowlerAction look = look(bowling, bowler);
        // Over the wicket the bowling arm is the one next to the stumps. A right-armer's body is then on the side a
        // bowler calls their left, which is +x, as Footmarks has their follow-through
        double beside = angle.wide() ? WIDE_OF_STUMPS_M : BESIDE_STUMPS_M;
        double bodyX = rightArm == over ? beside : -beside;
        // An arm away from upright lets the ball go lower, and further out from the body
        double arm = Math.toRadians(look.armDeg());
        double out = ARM_M + ARM_LENGTH_M * Math.sin(arm);
        double handX = bodyX + (rightArm ? -out : out);
        // As high as the stage's figure reaches with the arm upright, and a woman's figure is a little shorter
        double reach = (HIGHEST_RELEASE_M - ARM_LENGTH_M * (1 - Math.cos(arm)))
                * (category == Category.WOMEN ? WOMANS_SIZE : 1);
        Pace pace = pace(bowling);
        return switch (pace) {
            case FAST -> new BowlingAction(pace, bodyX, handX, reach, 16, 2_600, 4.5, look);
            case MEDIUM -> new BowlingAction(pace, bodyX, handX, reach - 0.02, 10, 2_000, 3, look);
            case SPIN -> new BowlingAction(pace, bodyX, handX, reach - 0.05, 4, 1_400, 1.2, look);
        };
    }

    /**
     * How a bowler's action looks. The engine knows nothing of it, so it's made up within what bowlers of their kind
     * do, from their name: the same bowler always bowls alike, and nothing is drawn from any generator. Most arms are
     * high, so few are made far from upright.
     */
    static BowlerAction look(BowlingAttributes bowling, String bowler) {
        BowlerStyle style = switch (bowling.style()) {
            case FAST -> BowlerStyle.FAST;
            case FAST_MEDIUM -> BowlerStyle.FAST_MEDIUM;
            case MEDIUM_FAST, MEDIUM -> BowlerStyle.MEDIUM;
            case FINGER_SPIN -> BowlerStyle.FINGER_SPIN;
            case WRIST_SPIN -> BowlerStyle.WRIST_SPIN;
        };
        // For each, the least and most of: arm from upright, chest-on, leap, leading arm's reach, flourish and stoop
        double[][] ranges = switch (style) {
            case FAST -> new double[][]{{0, 40}, {0, 1}, {.16, .34}, {1.6, 2.2}, {.3, 1}, {0, 1}};
            case FAST_MEDIUM -> new double[][]{{0, 35}, {0, 1}, {.1, .28}, {1.6, 2.2}, {.2, 1}, {0, 1}};
            case MEDIUM -> new double[][]{{0, 30}, {0, 1}, {.05, .2}, {1.5, 2.1}, {.1, .8}, {0, 1}};
            // A finger spinner bowls side-on, and a wrist spinner more chest-on, with the arm further round
            case FINGER_SPIN -> new double[][]{{0, 25}, {0, .4}, {.02, .1}, {1.6, 2.1}, {0, .6}, {0, .6}};
            case WRIST_SPIN -> new double[][]{{10, 35}, {.5, 1}, {0, .08}, {1.4, 1.9}, {.4, 1}, {.3, 1}};
        };
        double[] made = new double[ranges.length];
        for (int i = 0; i < ranges.length; i++) {
            double share = share(bowler, i);
            made[i] = ranges[i][0] + (ranges[i][1] - ranges[i][0]) * (i == 0 ? share * share : share);
        }
        return new BowlerAction(style, round(made[0]), round(made[1]), round(made[2]), round(made[3]),
                round(made[4]), round(made[5]));
    }

    /**
     * @return a share between 0 and 1 that follows from the name, a different one for each part of the action, as
     * a hash mixed as SplitMix64 mixes its numbers
     */
    private static double share(String name, int part) {
        long mixed = name.hashCode() * 0x9E3779B97F4A7C15L + (part + 1) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ (mixed >>> 30)) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94D049BB133111EBL;
        mixed ^= mixed >>> 31;
        return (mixed >>> 11) * 0x1.0p-53;
    }

    private static double round(double value) {
        return Math.round(value * 1_000) / 1_000.0;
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
