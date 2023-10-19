package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

import javax.annotation.Nullable;

public class BallResult {
    private int runs;
    private boolean wicket;
    private Player batter;

    private WicketType wicketType;
    @Nullable
    private Player fielder;

    public BallResult() {
    }

    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, @Nullable Player fielder) {
        this.runs = runs;
        this.wicket = wicket;
        this.batter = batter;
        this.wicketType = wicketType;
        this.fielder = fielder;
    }

    public int getRuns() {
        return runs;
    }

    public boolean isWicket() {
        return wicket;
    }

    public Player getBatter() {
        return batter;
    }

    public WicketType getWicketType() {
        return wicketType;
    }

    @Nullable
    public Player getFielder() {
        return fielder;
    }

    @Override
    public String toString() {
        return "BallResult{" +
                "runs=" + runs +
                ", wicket=" + wicket +
                ", batter=" + batter +
                '}';
    }
}
