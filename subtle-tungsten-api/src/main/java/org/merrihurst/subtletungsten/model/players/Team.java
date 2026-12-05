package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;

import java.util.List;

/**
 * Teams are identified by {@code id} alone, so equality ignores the name and players.
 *
 * @param wicketkeeper who keeps wicket: one of the players able to, or {@code null} if the team has none
 */
public record Team(List<Player> players, String name, long id, Player wicketkeeper) {
    public Team {
        Preconditions.checkArgument(players.size() == 11, "Teams have 11 players");
        if (wicketkeeper != null) {
            int index = players.indexOf(wicketkeeper);
            Preconditions.checkArgument(index >= 0 && players.get(index).wicketkeeper(),
                    "%s can't keep wicket for %s", wicketkeeper.name(), name);
            // The team's own copy of the player, which may differ from the one passed in, e.g. in form
            wicketkeeper = players.get(index);
        }
    }

    /**
     * A team kept for by the first wicketkeeper in the batting order, if it has one.
     */
    public Team(List<Player> players, String name, long id) {
        this(players, name, id, players.stream().filter(Player::wicketkeeper).findFirst().orElse(null));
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
