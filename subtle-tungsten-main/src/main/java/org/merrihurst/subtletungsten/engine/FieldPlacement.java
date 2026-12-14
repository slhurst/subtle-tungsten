package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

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

    /**
     * Places a side. It's asked every over of every match, so it sorts and counts by hand, where streams and boxed
     * indexes made it one of the larger costs of a simulated over. An XI always has a fielder for each of a field's
     * positions, even when its keeper bowls.
     */
    public static FieldPlacement of(Field field, Team bowlingTeam, Player bowler) {
        Player keeper = bowlingTeam.wicketkeeper();
        List<Position> positions = field.positions();
        List<Player> side = bowlingTeam.players();
        // Sorted as each is put in, behind those who catch as well, so equals stay in the order of the XI. A side
        // without a keeper has one more fielder than there are places, and the weakest catcher is the one left out
        Player[] byCatching = new Player[side.size()];
        int fielders = 0;
        for (int i = 0; i < side.size(); i++) {
            Player player = side.get(i);
            if (player.equals(bowler) || player.equals(keeper)) {
                continue;
            }
            int at = fielders++;
            while (at > 0 && byCatching[at - 1].fielding().fielding() < player.fielding().fielding()) {
                byCatching[at] = byCatching[at - 1];
                at--;
            }
            byCatching[at] = player;
        }
        int close = 0;
        int deep = 0;
        for (int i = 0; i < positions.size(); i++) {
            Depth depth = positions.get(i).depth();
            close += depth == Depth.CLOSE ? 1 : 0;
            deep += depth == Depth.DEEP ? 1 : 0;
        }
        // The best catchers are close in, and the quickest of the rest go to the deep. Between equally quick fielders
        // the one later in the catching order, the weaker catcher, goes, as more catches go to the ring, so a side
        // whose speed is all the same is placed as it was before speed was rated
        int rest = positions.size() - close;
        boolean[] inTheDeep = new boolean[rest];
        for (int chosen = 0; chosen < deep; chosen++) {
            int quickest = -1;
            for (int i = 0; i < rest; i++) {
                if (inTheDeep[i]) {
                    continue;
                }
                // The later of two as quick, so not strictly quicker
                if (quickest < 0 || speed(byCatching[close + i]) >= speed(byCatching[close + quickest])) {
                    quickest = i;
                }
            }
            inTheDeep[quickest] = true;
        }
        // Within each depth, positions are filled in the field's order, by fielders in their catching order
        Map<Position, Player> players = new EnumMap<>(Position.class);
        int nextClose = 0;
        int nextRing = 0;
        int nextDeep = 0;
        for (int i = 0; i < positions.size(); i++) {
            Position position = positions.get(i);
            switch (position.depth()) {
                case CLOSE -> players.put(position, byCatching[nextClose++]);
                case RING -> {
                    while (inTheDeep[nextRing]) {
                        nextRing++;
                    }
                    players.put(position, byCatching[close + nextRing++]);
                }
                case DEEP -> {
                    while (!inTheDeep[nextDeep]) {
                        nextDeep++;
                    }
                    players.put(position, byCatching[close + nextDeep++]);
                }
            }
        }
        return new FieldPlacement(field, players);
    }

    private static int speed(Player player) {
        return player.fielding().speed();
    }

    /**
     * @return where the player stands, or empty for the bowler, the keeper and anyone not in the field
     */
    public Optional<Position> positionOf(Player player) {
        return players.entrySet().stream().filter(e -> e.getValue().equals(player)).map(Map.Entry::getKey)
                .findFirst();
    }
}
