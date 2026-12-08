package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Who stands where in a field. The captain puts the best catchers close in, then in the ring, and the rest in the
 * deep. It's worked out from the field, side and bowler alone, so it needn't be saved: whoever asks about a ball later
 * finds the same players in the same places.
 *
 * @param field   where the fielders stand
 * @param players who is at each position. A side too short to fill the field leaves positions out
 */
public record FieldPlacement(Field field, Map<Position, Player> players) {

    public FieldPlacement {
        Objects.requireNonNull(field, "field");
        Map<Position, Player> copy = new EnumMap<>(Position.class);
        copy.putAll(players);
        players = Collections.unmodifiableMap(copy);
    }

    public static FieldPlacement of(Field field, Team bowlingTeam, Player bowler) {
        Player keeper = bowlingTeam.wicketkeeper();
        // Both sorts are stable, so equals stay in the order of the XI and of the positions
        List<Player> fielders = bowlingTeam.players().stream()
                .filter(p -> !p.equals(bowler) && !p.equals(keeper))
                .sorted(Comparator.comparingInt((Player p) -> p.fielding().fielding()).reversed())
                .toList();
        List<Position> positions = field.positions().stream()
                .sorted(Comparator.comparingInt((Position p) -> switch (p.depth()) {
                    case CLOSE -> 0;
                    case RING -> 1;
                    case DEEP -> 2;
                }))
                .toList();
        Map<Position, Player> players = new EnumMap<>(Position.class);
        for (int i = 0; i < Math.min(positions.size(), fielders.size()); i++) {
            players.put(positions.get(i), fielders.get(i));
        }
        return new FieldPlacement(field, players);
    }

    /**
     * @return where the player stands, or empty for the bowler, the keeper and anyone not in the field
     */
    public Optional<Position> positionOf(Player player) {
        return players.entrySet().stream().filter(e -> e.getValue().equals(player)).map(Map.Entry::getKey)
                .findFirst();
    }
}
