package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The players each side has brought to a match beyond its XI, from whom it can replace a concussed batter. A match
 * with no squad behind it, as one set up outside a career is, has {@link #NONE}, and a concussed batter there can't be
 * replaced.
 *
 * @param sides by team id, each side's reserves, in the order its selectors would turn to them
 */
public record Reserves(Map<Long, List<Player>> sides) {

    public static final Reserves NONE = new Reserves(Map.of());

    public Reserves {
        Map<Long, List<Player>> copied = new HashMap<>();
        sides.forEach((id, players) -> copied.put(id, List.copyOf(Objects.requireNonNull(players, "players"))));
        sides = Map.copyOf(copied);
    }

    /**
     * @return the side's reserves, or none if it brought nobody
     */
    public List<Player> of(Team team) {
        return sides.getOrDefault(team.id(), List.of());
    }
}
