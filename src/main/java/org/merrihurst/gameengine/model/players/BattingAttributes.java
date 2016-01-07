package org.merrihurst.gameengine.model.players;

public class BattingAttributes {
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
