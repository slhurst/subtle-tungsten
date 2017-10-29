package org.merrihurst.gameengine.model.players;

import java.io.Serializable;

public class BattingAttributes implements Serializable {
    public final int overallRating;

    public BattingAttributes(int overallRating) {
        this.overallRating = overallRating;
    }

    @Override
    public String toString() {
        return "BattingAttributes{" +
                "overallRating=" + overallRating +
                '}';
    }
}
