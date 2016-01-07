package org.merrihurst.gameengine.model.players;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;

public class Team {
    private final ImmutableList<Player> players;

    public Team(ImmutableList<Player> players) {
        Preconditions.checkArgument(players.size() == 11, "Teams have 11 players");
        this.players = players;
    }

    public ImmutableList<Player> getPlayers() {
        return players;
    }
}
