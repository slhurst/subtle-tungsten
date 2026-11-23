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

    /**
     * @return the team's wicketkeeper, or {@code null} if it has none
     */
    public Player wicketkeeper() {
        return players.stream().filter(Player::wicketkeeper).findFirst().orElse(null);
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
