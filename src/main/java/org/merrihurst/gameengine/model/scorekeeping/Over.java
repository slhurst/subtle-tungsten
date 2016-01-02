package org.merrihurst.gameengine.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.gameengine.model.Result;
import org.merrihurst.gameengine.model.players.Player;

public class Over {
    public final Player bowler;
    public final ImmutableList<Player> playerWhoFaced;
    public final ImmutableList<Result> results;

    public Over(Player bowler, ImmutableList<Player> playerWhoFaced, ImmutableList<Result> results) {
        this.bowler = bowler;
        this.playerWhoFaced = playerWhoFaced;
        this.results = results;
    }
}
