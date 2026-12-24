package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

/**
 * The wind as the bowler of an over feels it, and what it's worth to them. A quick bowler with it behind them is a
 * little quicker and tires less, and one running into it the reverse. A spinner bowling into it gets drift. And one
 * across the pitch helps the ball that swings the way it's blowing and holds up the one that swings against it, so it
 * suits a right-armer from one end and a left-armer from the other.
 * <p>
 * Each is worth as much one way as it costs the other, so over every wind and both ends they come to nothing, and
 * {@link #NONE} is worth exactly nothing. Nothing here draws a number.
 *
 * @param behind how hard it blows with the bowler, in miles an hour, and negative for a wind in their face
 * @param across how hard it blows from their left to their right, and negative for right to left
 */
public record Breeze(double behind, double across) {

    /** No wind to feel. */
    public static final Breeze NONE = new Breeze(0, 0);

    /**
     * The bowling rating points a seamer gains for each mile an hour behind them. It's a tenth of a mile an hour on the
     * ball, at what pace is worth ({@code AttributeBasedBallCalculator}'s half a point).
     */
    static final double PACE_RATING_PER_MPH = 0.05;

    /**
     * The rating points a spinner with their usual movement gains for each mile an hour in their face, which holds the
     * ball up and makes it drift. A fresh breeze is worth about half what turning the ball away from the bat is.
     */
    static final double DRIFT_RATING_PER_MPH = 0.15;

    /**
     * The rating points a seamer who swings a new ball as much as they do everything else gains for each mile an hour
     * blowing the way it swings. A fresh breeze is worth about half as much as cloud cover, and less as the ball ages.
     */
    static final double SWING_RATING_PER_MPH = 0.2;

    /** How much further the ball swings for each mile an hour the way it's going, as a share of what it would. */
    static final double SWING_PER_MPH = 0.03;

    /** How much more an over takes out of a seamer for each mile an hour in their face, as a share. */
    static final double EFFORT_PER_MPH = 0.012;

    /**
     * What a captain expects the tiring to be worth over a spell, in rating points a mile an hour, for choosing which
     * end suits a seamer. It isn't added to any ball's odds, where the tiredness itself counts.
     */
    static final double SPELL_RATING_PER_MPH = 0.1;

    /**
     * @param towards the end the over is bowled towards
     */
    public static Breeze of(Wind wind, End towards) {
        if (wind.calm()) {
            return NONE;
        }
        // Bearing 0 is beyond end A, and a right-hander's off side, the bowler's left, is a quarter turn on from the
        // way the ball is going (see GroundEffect.bearing)
        int ball = towards == End.A ? 0 : 180;
        return new Breeze(wind.along(ball), wind.along(ball - 90));
    }

    public boolean none() {
        return behind == 0 && across == 0;
    }

    /**
     * It's added to what the light does for a pink ball ({@link PinkBall}), which is worth the same in a calm, and asks
     * the light only whether an old ball would reverse, and so go the other way with the wind.
     *
     * @return the bowling rating points it's worth to this bowler with a ball of this age
     */
    public double rating(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        if (none()) {
            return 0;
        }
        if (bowling.style().isSpin()) {
            return -behind * DRIFT_RATING_PER_MPH * AttributeBasedBallCalculator.movementFactor(bowling);
        }
        return behind * PACE_RATING_PER_MPH + withTheSwing(bowling, ballAge, light) * SWING_RATING_PER_MPH
                * Swing.inTheBall(bowling, ballAge, light) * BowlerCraft.swingFactor(bowling);
    }

    /**
     * What a captain adds to a bowler coming on at this end for the wind. A bowler could be kept for the other end
     * instead, where the wind is the other way round and so costs them what it's worth here, so it counts twice.
     */
    public double endPreference(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        if (none()) {
            return 0;
        }
        double spell = bowling.style().isSpin() ? 0 : behind * SPELL_RATING_PER_MPH;
        return 2 * (rating(bowling, ballAge, light) + spell);
    }

    /**
     * @return how many times as far as it would in a calm the ball swings, for a seamer
     */
    public double swing(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        return none() ? 1 : Math.clamp(1 + SWING_PER_MPH * withTheSwing(bowling, ballAge, light), 0.4, 1.6);
    }

    /**
     * @return how many times as much as in a calm an over takes out of a bowler of this style. A spinner's few steps
     * are the same whichever way it blows
     */
    public double effort(BowlingStyle style) {
        return none() || style.isSpin() ? 1 : Math.clamp(1 - EFFORT_PER_MPH * behind, 0.6, 1.4);
    }

    /**
     * @return how hard it blows the way the bowler swings a ball of this age
     */
    private double withTheSwing(BowlingAttributes bowling, int ballAge, PlayingLight light) {
        return across * Swing.direction(bowling, ballAge, light);
    }
}
