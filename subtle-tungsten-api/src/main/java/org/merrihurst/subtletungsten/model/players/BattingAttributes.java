package org.merrihurst.subtletungsten.model.players;

public class BattingAttributes {
    private int overallRating;

    public BattingAttributes() {
    }

    public BattingAttributes(int overallRating) {
        this.setOverallRating(overallRating);
    }

    @Override
    public String toString() {
        return "BattingAttributes{" +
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
