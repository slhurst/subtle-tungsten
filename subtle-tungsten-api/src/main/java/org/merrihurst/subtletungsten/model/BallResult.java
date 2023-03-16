package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

public class BallResult {
    private int runs;
    private boolean wicket;
    private Player batter;

    private WicketType wicketType;

    public BallResult() {
    }

    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType) {
        this.runs = runs;
        this.wicket = wicket;
        this.batter = batter;
        this.wicketType = wicketType;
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

    @Override
    public String toString() {
        return "BallResult{" +
                "runs=" + runs +
                ", wicket=" + wicket +
                ", batter=" + batter +
                '}';
    }
}
