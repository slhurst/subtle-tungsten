package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;

import java.util.ArrayList;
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

    /**
     * @return the XI with {@code in} in place of {@code out}, batting where they did. The keeper keeps wicket still,
     * unless it's them who is replaced, when the first wicketkeeper left in the order takes over
     * @throws IllegalArgumentException if {@code out} isn't in the XI, or {@code in} already is
     */
    public Team withReplacement(Player out, Player in) {
        int index = players.indexOf(out);
        Preconditions.checkArgument(index >= 0, "%s isn't in the %s XI", out.name(), name);
        Preconditions.checkArgument(!players.contains(in), "%s is already in the %s XI", in.name(), name);
        List<Player> replaced = new ArrayList<>(players);
        replaced.set(index, in);
        return out.equals(wicketkeeper) ? new Team(List.copyOf(replaced), name, id)
                : new Team(List.copyOf(replaced), name, id, wicketkeeper);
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
