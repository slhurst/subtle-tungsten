package org.merrihurst.subtletungsten.model.players;

/*
Add length accuracy, line accuracy, swing, spin, run up length, release height, closeness to stumps
 */
public record BowlingAttributes(int overallRating, int speedInMph) {
    private static final int DEFAULT_SPEED_IN_MPH = 80;

    public BowlingAttributes(int overallRating) {
        this(overallRating, DEFAULT_SPEED_IN_MPH);
    }
}
