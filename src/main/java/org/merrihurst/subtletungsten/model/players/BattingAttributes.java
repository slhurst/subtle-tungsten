package org.merrihurst.subtletungsten.model.players;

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
