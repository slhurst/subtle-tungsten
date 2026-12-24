package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

/**
 * Which way a seamer swings the ball and how much there is in a ball of its age, in one place so that where a ball lands
 * ({@code Delivering}) and what the wind does to it ({@link Breeze}) go by the same swing.
 */
public final class Swing {

    /** What an old ball that reverses swings, as a share of a new one's. */
    private static final double REVERSE = 0.5;

    private Swing() {
    }

    /**
     * A pink ball's lacquer lasts, so it hardly ever roughens enough on one side to go the other way.
     *
     * @return whether the ball is old enough to reverse for a bowler this quick
     */
    private static boolean reverses(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        return !light.pinkBall()
                && (bowling.style() == BowlingStyle.FAST || bowling.style() == BowlingStyle.FAST_MEDIUM)
                && ballAge > AttributeBasedBallCalculator.REVERSE_SWING_FROM;
    }

    /**
     * Right-armers swing the ball towards their left, away from a right-hander, and left-armers towards their right. A
     * ball that reverses goes the other way.
     *
     * @return 1 for a ball that swings to the bowler's right and -1 for one that swings to their left
     */
    public static int direction(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        return (bowling.arm() == BowlingArm.RIGHT ? -1 : 1) * (reverses(bowling, ballAge, light) ? -1 : 1);
    }

    /**
     * Conventional swing fades more slowly than the calculator's help from the new ball, as an old ball still moves a
     * little.
     *
     * @return how much a ball of this age swings for a seamer, from 0 to a new ball's 1
     */
    public static double inTheBall(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        return reverses(bowling, ballAge, light) ? REVERSE
                : Math.max(0, 1 - (double) ballAge / (2 * AttributeBasedBallCalculator.NEW_BALL_OVERS));
    }
}
