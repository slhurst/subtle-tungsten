package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

/*
Add length accuracy, line accuracy, swing, spin, run up length, release height, closeness to stumps
 */
public record BowlingAttributes(int overallRating, BowlingArm arm, BowlingStyle style, int speedInMph) {

    /** Slower than the slowest spinners */
    public static final int MIN_SPEED_IN_MPH = 30;
    /** Quicker than the fastest recorded delivery (about 100mph) */
    public static final int MAX_SPEED_IN_MPH = 105;

    public BowlingAttributes {
        Objects.requireNonNull(arm, "arm");
        Objects.requireNonNull(style, "style");
        if (speedInMph < MIN_SPEED_IN_MPH || speedInMph > MAX_SPEED_IN_MPH) {
            throw new IllegalArgumentException("speedInMph must be between " + MIN_SPEED_IN_MPH + " and "
                    + MAX_SPEED_IN_MPH + ": " + speedInMph);
        }
    }

    /**
     * A bowler of the given type who bowls at that type's typical speed.
     */
    public BowlingAttributes(int overallRating, BowlingArm arm, BowlingStyle style) {
        this(overallRating, arm, style, style.typicalSpeedInMph());
    }

    /**
     * A right-arm medium-fast bowler.
     */
    public BowlingAttributes(int overallRating) {
        this(overallRating, BowlingArm.RIGHT, BowlingStyle.MEDIUM_FAST);
    }

    /**
     * @return e.g. "Right-arm fast-medium"
     */
    public String bowlingType() {
        return arm.description() + " " + style.description();
    }
}
