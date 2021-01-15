package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;

import java.util.List;

public class Team {
    private final List<Player> players;
    private final String name;
    private final long id;

    public Team(List<Player> players, String name, long id) {
        this.name = name;
        this.id = id;
        Preconditions.checkArgument(players.size() == 11, "Teams have 11 players");
        this.players = players;
    }

    public List<Player> getPlayers() {
        return players;
    }

    public String getName() {
        return name;
    }

    public long getId() {
        return id;
    }

    @Override
    public String toString() {
        return "Team{" +
                "players=" + players +
                ", name='" + name + '\'' +
                ", id=" + id +
                '}';
    }
}
