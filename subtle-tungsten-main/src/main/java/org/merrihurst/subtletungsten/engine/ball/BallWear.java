package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.MatchType;

import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.NEW_BALL_OVERS;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.REVERSE_SWING_BUILDS_OVER;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.REVERSE_SWING_FROM;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.SOFT_BALL_OVERS;

/**
 * What the ball's wear does beyond its help to the seamers (see {@link AttributeBasedBallCalculator#ballAgeRating}): a
 * hard new ball comes off the bat faster, so more shots reach the rope, and a soft one less; and a spinner can't grip
 * a new ball's lacquer, so finds it harder to turn, but grips a worn old one better. They're what make taking a
 * multi-day match's new ball a choice, rather than something every captain does as soon as it's due.
 * <p>
 * Only a multi-day match's ball lasts long enough for its wear to matter so: a limited-overs innings is over before
 * its ball is old, and its powerplays already give the new ball's runs. The engine was calibrated without any of it,
 * so {@link #NEUTRAL} changes nothing, and the simulator's neutral mode plays with it.
 *
 * @param spinRating     bowling rating points a spinner gains, or loses when negative, scaled like the other
 *                       conditions by how much they move the ball (see {@link AttributeBasedBallCalculator#movementFactor})
 * @param boundaryFactor what the share of scoring shots that reach the rope is multiplied by
 */
public record BallWear(double spinRating, double boundaryFactor) {

    /**
     * A ball whose wear does nothing beyond what the engine was calibrated with.
     */
    public static final BallWear NEUTRAL = new BallWear(0, 1);

    /**
     * Bowling rating points a spinner loses with a brand-new ball, which they can't grip. It fades evenly to nothing by
     * the time the ball is {@link AttributeBasedBallCalculator#NEW_BALL_OVERS} overs old, as the new ball's help to the
     * seamers does. It's most of what the new ball is worth to a seamer, which is why captains so seldom open with spin.
     */
    static final double NEW_BALL_SPIN_RATING = -8;

    /**
     * Bowling rating points a spinner gains with an old ball, rough enough to grip. It builds over the same overs as
     * reverse swing, from {@link AttributeBasedBallCalculator#REVERSE_SWING_FROM}, as both come of one side of the ball
     * roughening. It's less than the new ball costs, as spinners bowl far more with an old ball than a new one, and
     * a worn pitch already helps them late in a match.
     */
    static final double OLD_BALL_SPIN_RATING = 3;

    /**
     * How many times as many of the scoring shots reach the rope off a brand-new ball. It fades evenly to none extra
     * by the time the ball is {@link AttributeBasedBallCalculator#NEW_BALL_OVERS} overs old.
     */
    static final double NEW_BALL_BOUNDARIES = 1.12;

    /**
     * How many times as many of the scoring shots reach the rope off a soft ball, which it becomes evenly over the
     * {@link AttributeBasedBallCalculator#SOFT_BALL_OVERS} overs after the new ball has stopped helping, as the seamers'
     * soft ball does. Over the 80 overs before a new ball is due, it about takes back the new ball's extra boundaries,
     * so a side that takes each new ball as it falls due scores much as before the ball's wear counted.
     */
    static final double SOFT_BALL_BOUNDARIES = 0.985;

    /**
     * @param ageInPlay how many overs old the ball plays as (see the engine's {@code BallChanges})
     * @return what the ball's wear does in a match of this type: nothing outside a multi-day match
     */
    public static BallWear of(MatchType type, int ageInPlay) {
        if (!type.isMultiDay()) {
            return NEUTRAL;
        }
        double newness = Math.clamp(1 - ageInPlay / (double) NEW_BALL_OVERS, 0, 1);
        double softness = Math.clamp((ageInPlay - NEW_BALL_OVERS) / (double) SOFT_BALL_OVERS, 0, 1);
        double roughness = Math.clamp((ageInPlay - REVERSE_SWING_FROM) / (double) REVERSE_SWING_BUILDS_OVER, 0, 1);
        return new BallWear(NEW_BALL_SPIN_RATING * newness + OLD_BALL_SPIN_RATING * roughness,
                1 + (NEW_BALL_BOUNDARIES - 1) * newness + (SOFT_BALL_BOUNDARIES - 1) * softness);
    }

    /**
     * @return whether the wear does nothing, so that the calculator can leave its sums exactly as they were
     */
    public boolean none() {
        return spinRating == 0 && boundaryFactor == 1;
    }
}
