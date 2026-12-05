package org.merrihurst.subtletungsten.model.players;

import com.google.common.base.Preconditions;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The players a side picks its XI from. The default XI bats in squad order; a picked XI bats in the order it's
 * picked, and plays as a {@link Team} with the squad's name and id.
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
     * @param names the names of the 11 players to pick, in batting order
     * @return the XI, batting in the order given, with the first wicketkeeper in that order keeping
     * @throws IllegalArgumentException if the names aren't 11 different squad players including a wicketkeeper
     */
    public Team pick(Collection<String> names) {
        return pick(players, name, id, names);
    }

    /**
     * @param keeper the name of the player to keep wicket, or {@code null} for the first wicketkeeper in the order
     * @return the XI, batting in the order given
     * @throws IllegalArgumentException if the names aren't 11 different squad players including a wicketkeeper, or
     *                                  the keeper isn't one of the wicketkeepers among them
     */
    public Team pick(Collection<String> names, String keeper) {
        Team xi = pick(names);
        if (keeper == null) {
            return xi;
        }
        Player chosen = xi.players().stream().filter(p -> p.name().equals(keeper) && p.wicketkeeper()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Your wicketkeeper must be a keeper in your XI"));
        return new Team(xi.players(), name, id, chosen);
    }

    private static Team pick(List<Player> players, String name, long id, Collection<String> names) {
        Set<String> picked = Set.copyOf(names);
        Preconditions.checkArgument(picked.size() == names.size(), "A player can only be picked once");
        Preconditions.checkArgument(picked.size() == 11, "Pick 11 players, not %s", picked.size());
        Map<String, Player> byName = players.stream().collect(Collectors.toMap(Player::name, p -> p, (a, b) -> a));
        List<Player> xi = names.stream().map(byName::get).filter(Objects::nonNull).toList();
        Preconditions.checkArgument(xi.size() == 11, "Only players in the %s squad can be picked", name);
        Preconditions.checkArgument(xi.stream().anyMatch(Player::wicketkeeper), "Pick a wicketkeeper");
        return new Team(xi, name, id);
    }

    public Team defaultTeam() {
        return pick(players.stream().map(Player::name).filter(defaultXi::contains).toList());
    }
}
