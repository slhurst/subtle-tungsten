package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;

import java.util.List;

/**
 * Teams are identified by {@code id} alone, so equality ignores the name and players.
 */
public record Team(List<Player> players, String name, long id) {
    public Team {
        Preconditions.checkArgument(players.size() == 11, "Teams have 11 players");
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Team team && id == team.id;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(id);
    }
}
