package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Who stands where in a field. The captain puts the best catchers close in, the quickest of the rest in the deep,
 * and the others in the ring. It's worked out from the field, side and bowler alone, so it needn't be saved: whoever
 * asks about a ball later finds the same players in the same places.
 *
 * @param field   where the fielders stand
 * @param players who is at each position, which {@link #of} fills from the side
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
        // The sort is stable, so equals stay in the order of the XI. A side without a keeper has one more fielder than
        // there are places, and the weakest catcher is the one left out
        List<Player> byCatching = bowlingTeam.players().stream()
                .filter(p -> !p.equals(bowler) && !p.equals(keeper))
                .sorted(Comparator.comparingInt((Player p) -> p.fielding().fielding()).reversed())
                .limit(field.positions().size())
                .toList();
        // Within each depth, positions are filled in the field's order
        Map<Depth, List<Position>> positions = new EnumMap<>(Depth.class);
        for (Depth depth : Depth.values()) {
            positions.put(depth, field.positions().stream().filter(p -> p.depth() == depth).toList());
        }
        int close = positions.get(Depth.CLOSE).size();
        List<Player> rest = byCatching.subList(close, byCatching.size());
        // The quickest of the rest go to the deep. Between equally quick fielders the one later in the catching order,
        // the weaker catcher, goes, as more catches go to the ring, so a side whose speed is all the same is placed as
        // it was before speed was rated. The chosen keep their catching order, as they did then
        Comparator<Integer> quickestFirst = Comparator.comparingInt((Integer i) -> rest.get(i).fielding().speed())
                .reversed();
        Comparator<Integer> laterFirst = Comparator.reverseOrder();
        Set<Integer> deepIndexes = IntStream.range(0, rest.size()).boxed()
                .sorted(quickestFirst.thenComparing(laterFirst))
                .limit(positions.get(Depth.DEEP).size())
                .collect(Collectors.toSet());
        List<Player> deep = new ArrayList<>();
        List<Player> ring = new ArrayList<>();
        for (int i = 0; i < rest.size(); i++) {
            (deepIndexes.contains(i) ? deep : ring).add(rest.get(i));
        }
        Map<Position, Player> players = new EnumMap<>(Position.class);
        place(players, positions.get(Depth.CLOSE), byCatching);
        place(players, positions.get(Depth.RING), ring);
        place(players, positions.get(Depth.DEEP), deep);
        return new FieldPlacement(field, players);
    }

    private static void place(Map<Position, Player> players, List<Position> positions, List<Player> fielders) {
        for (int i = 0; i < positions.size(); i++) {
            players.put(positions.get(i), fielders.get(i));
        }
    }

    /**
     * @return where the player stands, or empty for the bowler, the keeper and anyone not in the field
     */
    public Optional<Position> positionOf(Player player) {
        return players.entrySet().stream().filter(e -> e.getValue().equals(player)).map(Map.Entry::getKey)
                .findFirst();
    }
}
