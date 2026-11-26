package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

/*
Add length accuracy, line accuracy, swing, spin, run up length, release height, closeness to stumps
 */
public record BowlingAttributes(int overallRating, BowlingArm arm, BowlingStyle style, int speedInMph) {

    public BowlingAttributes {
        Objects.requireNonNull(arm, "arm");
        Objects.requireNonNull(style, "style");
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
