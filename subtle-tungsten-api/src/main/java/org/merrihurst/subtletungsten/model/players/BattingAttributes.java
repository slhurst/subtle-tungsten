package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;

public class BattingAttributes {
    private int overallRating;
    private int aggression; // 0 least, 11 max
    public static int MAX_AGGRESSION = 12;

    public BattingAttributes() {
    }

    public BattingAttributes(int overallRating, int aggression) {
        Preconditions.checkArgument(aggression >= 0 && aggression <= MAX_AGGRESSION, "Aggression has to be between 0 and "+MAX_AGGRESSION +" (inclusive)");
        this.aggression = aggression;
        this.setOverallRating(overallRating);
    }

    @Override
    public String toString() {
        return "BattingAttributes{" +
                "overallRating=" + overallRating +
                ", aggression=" + aggression +
                '}';
    }

    public int getOverallRating() {
        return overallRating;
    }

    public void setOverallRating(int overallRating) {
        this.overallRating = overallRating;
    }

    public int getAggression() {
        return aggression;
    }

    public void setAggression(int aggression) {
        Preconditions.checkArgument(aggression >= 0 && aggression <= MAX_AGGRESSION, "Aggression has to be between 0 and "+MAX_AGGRESSION +" (inclusive)");
        this.aggression = aggression;
    }
}
