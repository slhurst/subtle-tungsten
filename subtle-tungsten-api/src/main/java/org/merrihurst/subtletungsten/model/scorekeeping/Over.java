package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;
import java.util.Set;

public class Over {
    private Player bowler;
    private List<BallResult> ballResults;
    private Set<Player> battersAtEndOfOver;

    public Over() {
    }

    public Over(Player bowler, ImmutableList<BallResult> ballResults, ImmutableSet<Player> battersAtEndOfOver) {
        this.bowler = bowler;
        this.ballResults = ballResults;
        Preconditions.checkArgument(battersAtEndOfOver.size() <= 2, "There can only be two batters at a time!");
        this.battersAtEndOfOver = battersAtEndOfOver;
    }

    @Override
    public String toString() {
        return "Over{" +
                "bowler=" + bowler +
                ", ballResults=" + ballResults +
                ", battersAtEndOfOver=" + battersAtEndOfOver +
                '}';
    }

    public Player getBowler() {
        return bowler;
    }

    public List<BallResult> getBallResults() {
        return ballResults;
    }

    public Set<Player> getBattersAtEndOfOver() {
        return battersAtEndOfOver;
    }
}
