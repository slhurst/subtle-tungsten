package org.merrihurst.subtletungsten.model.players;

public class BowlingAttributes {
    private int overallRating;

    public BowlingAttributes() {
    }

    public BowlingAttributes(int overallRating) {
        this.setOverallRating(overallRating);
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
}
