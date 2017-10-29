package org.merrihurst.gameengine.model.players;

import java.io.Serializable;

public class BowlingAttributes implements Serializable {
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
