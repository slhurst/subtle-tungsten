package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;

public class Over {
    private Player bowler;
    private List<BallResult> ballResults;
    private Player nextOverStriker;
    private Player nextOverNonStriker;

    public Over() {
    }

    public Over(Player bowler, ImmutableList<BallResult> ballResults, Player nextOverStriker, Player nextOverNonStriker) {
        this.bowler = bowler;
        this.ballResults = ballResults;
        this.nextOverStriker = nextOverStriker;
        this.nextOverNonStriker = nextOverNonStriker;
    }

    @Override
    public String toString() {
        return "Over{" +
                "bowler=" + bowler +
                ", ballResults=" + ballResults +
                ", nextOverStriker=" + nextOverStriker +
                ", nextOverNonStriker=" + nextOverNonStriker +
                '}';
    }

    public Player getBowler() {
        return bowler;
    }

    public List<BallResult> getBallResults() {
        return ballResults;
    }

    public Player getNextOverStriker() {
        return nextOverStriker;
    }

    public void setNextOverStriker(Player nextOverStriker) {
        this.nextOverStriker = nextOverStriker;
    }

    public Player getNextOverNonStriker() {
        return nextOverNonStriker;
    }

    public void setNextOverNonStriker(Player nextOverNonStriker) {
        this.nextOverNonStriker = nextOverNonStriker;
    }
}
