package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The players a side picks its XI from, in batting order. A picked XI keeps that order, and plays as a {@link Team}
 * with the squad's name and id.
 */
public record Squad(List<Player> players, String name, long id, Set<String> defaultXi) {
    public static final int MIN_PLAYERS = 15;
    public static final int MAX_PLAYERS = 18;

    public Squad {
        players = List.copyOf(players);
        defaultXi = Set.copyOf(defaultXi);
        Preconditions.checkArgument(players.size() >= MIN_PLAYERS && players.size() <= MAX_PLAYERS,
                "Squads have %s to %s players, not %s", MIN_PLAYERS, MAX_PLAYERS, players.size());
        Preconditions.checkArgument(Set.copyOf(players).size() == players.size(), "A player can only be in a squad once");
        // The fields aren't set until the constructor ends, so check the default XI without them
        pick(players, name, id, defaultXi);
    }

    /**
     * @param names the names of the 11 players to pick, in any order
     * @return the XI, batting in squad order
     * @throws IllegalArgumentException if the names aren't 11 different squad players including a wicketkeeper
     */
    public Team pick(Collection<String> names) {
        return pick(players, name, id, names);
    }

    private static Team pick(List<Player> players, String name, long id, Collection<String> names) {
        Set<String> picked = Set.copyOf(names);
        Preconditions.checkArgument(picked.size() == 11, "Pick 11 players, not %s", picked.size());
        List<Player> xi = players.stream().filter(p -> picked.contains(p.name())).toList();
        Preconditions.checkArgument(xi.size() == 11, "Only players in the %s squad can be picked", name);
        Preconditions.checkArgument(xi.stream().anyMatch(Player::wicketkeeper), "Pick a wicketkeeper");
        return new Team(xi, name, id);
    }

    public Team defaultTeam() {
        return pick(defaultXi);
    }
}
