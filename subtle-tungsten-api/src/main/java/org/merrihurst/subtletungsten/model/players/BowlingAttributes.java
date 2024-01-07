package org.merrihurst.subtletungsten.model.players;

public class BowlingAttributes {
    private int overallRating;
    private int speedInMph;

    public BowlingAttributes() {
    }

    public BowlingAttributes(int overallRating) {
        this.setOverallRating(overallRating);
        this.speedInMph = 80;
    }

    @Override
    public String toString() {
        return "BowlingAttributes{" +
                "overallRating=" + getOverallRating() +
                '}';
    }

    public int getOverallRating() {
        return overallRating;
    }

    public void setOverallRating(int overallRating) {
        this.overallRating = overallRating;
    }

    public int getSpeedInMph() {
        return speedInMph;
    }
}
