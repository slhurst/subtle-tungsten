package org.merrihurst.subtletungsten.model.players;

public class BowlingAttributes {
    public final int overallRating;

    public BowlingAttributes(int overallRating) {
        this.overallRating = overallRating;
    }

    @Override
    public String toString() {
        return "BowlingAttributes{" +
                "overallRating=" + overallRating +
                '}';
    }
}
