package org.merrihurst.gameengine.model.scorekeeping;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import org.merrihurst.gameengine.model.Result;
import org.merrihurst.gameengine.model.players.Player;

public class Over {
    public final Player bowler;
    public final ImmutableList<Player> playerWhoFaced;
    public final ImmutableList<Result> results;
    public final ImmutableSet<Player> battersAtEndOfOver;

    public Over(Player bowler, ImmutableList<Player> playerWhoFaced, ImmutableList<Result> results, ImmutableSet<Player> battersAtEndOfOver) {
        this.bowler = bowler;
        this.playerWhoFaced = playerWhoFaced;
        this.results = results;
        Preconditions.checkArgument(battersAtEndOfOver.size() <= 2, "There can only be two batters at a time!");
        this.battersAtEndOfOver = battersAtEndOfOver;
    }
}
