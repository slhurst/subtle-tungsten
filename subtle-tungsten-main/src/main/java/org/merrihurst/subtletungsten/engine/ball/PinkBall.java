package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.NEW_BALL_OVERS;

/**
 * What a day-night match's pink ball does that a red one doesn't ({@code docs/day-night.md}). It swings and seams more
 * once the lights are on, most at twilight, and a new one most of all; its extra lacquer keeps it from roughening, so
 * it seldom reverses and gives a spinner a little less to grip. By day it's otherwise a red ball.
 * <p>
 * Each is rating points, scaled like the other conditions by how much the bowler moves the ball. The captains go by the
 * same points, so they judge the lights about right. {@link PlayingLight#ORDINARY} light is worth nothing.
 */
public final class PinkBall {

    /** Bowling rating points a seamer gains at twilight, when the ball is hardest to see. */
    static final double TWILIGHT_RATING = 15;

    /** Bowling rating points a seamer gains after dark, under the floodlights alone. */
    static final double FLOODLIT_RATING = 11;

    /**
     * Bowling rating points a seamer gains under the lights with a brand-new ball, on top of the light's and of any new
     * ball's. It fades evenly to nothing by the time the ball is {@link AttributeBasedBallCalculator#NEW_BALL_OVERS}
     * overs old, as the new ball's help does.
     */
    static final double NEW_BALL_RATING = 10;

    /** How much of the reverse swing a red ball would have a pink one loses. */
    static final double REVERSE_SWING_LOST = 0.75;

    /** Bowling rating points a spinner loses, whatever the light. */
    static final double SPIN_RATING = -3;

    private PinkBall() {
    }

    /**
     * @param ballAge how many overs old the ball plays as
     * @return the rating points the ball is worth to the bowler in that light, beyond what a red one of its age is
     */
    public static double rating(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        if (!light.pinkBall()) {
            return 0;
        }
        double inTheLight = lightRating(bowling, ballAge, light);
        return bowling.style().isSpin() ? inTheLight : inTheLight - BowlerCraft.swingFactor(bowling)
                * REVERSE_SWING_LOST * AttributeBasedBallCalculator.reverseSwingRating(bowling.style(), ballAge);
    }

    /**
     * As {@link #rating}, but for the reverse swing it loses, which is what a captain weighs one bowler against another
     * by: they never count on reverse swing, so mustn't mark a quick bowler down for losing it.
     */
    public static double lightRating(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        if (!light.pinkBall()) {
            return 0;
        }
        if (bowling.style().isSpin()) {
            return AttributeBasedBallCalculator.movementFactor(bowling) * SPIN_RATING;
        }
        double newness = light.underLights() ? Math.clamp(1 - ballAge / (double) NEW_BALL_OVERS, 0, 1) : 0;
        double fromLight = switch (light) {
            case TWILIGHT -> TWILIGHT_RATING;
            case FLOODLIT -> FLOODLIT_RATING;
            case AFTERNOON, ORDINARY -> 0;
        };
        return BowlerCraft.swingFactor(bowling) * (fromLight + NEW_BALL_RATING * newness);
    }
}
