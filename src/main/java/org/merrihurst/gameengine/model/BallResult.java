package org.merrihurst.gameengine.model;

import org.merrihurst.gameengine.model.players.Player;

import java.io.Serializable;

public class BallResult implements Serializable {
    private final int runs;
    private final boolean wicket;

    @Override
    public String toString() {
        return "BallResult{" +
                "runs=" + runs +
                ", wicket=" + wicket +
                ", batter=" + batter +
                '}';
    }

    private final Player batter;

    public BallResult(int runs, boolean wicket, Player batter) {
        this.runs = runs;
        this.wicket = wicket;
        this.batter = batter;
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
}
