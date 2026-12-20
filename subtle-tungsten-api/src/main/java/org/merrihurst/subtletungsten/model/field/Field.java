package org.merrihurst.subtletungsten.model.field;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * Where the nine fielders other than the bowler and keeper stand. Two fields with the same positions are equal, in
 * whatever order they were given, because who stands where isn't part of the field. A field may break the fielding
 * restrictions, which depend on the format and phase; {@link FieldRestrictions#check} says whether it does.
 *
 * @param positions nine different positions, kept in the order {@link Position} declares them
 */
public record Field(List<Position> positions) {

    /** How many fielders a field places. */
    public static final int SIZE = 9;

    public Field {
        positions = positions.stream().sorted().toList();
        if (positions.size() != SIZE || positions.stream().distinct().count() != SIZE) {
            throw new IllegalArgumentException("A field needs " + SIZE + " different positions: " + positions);
        }
    }

    public static Field of(Position... positions) {
        return new Field(Arrays.asList(positions));
    }

    public boolean has(Position position) {
        return positions.contains(position);
    }

    /**
     * @return how many of the fielders stand in positions that match
     */
    public int count(Predicate<Position> matching) {
        int count = 0;
        // Not a stream, as the engine asks this several times a ball
        for (int i = 0; i < positions.size(); i++) {
            if (matching.test(positions.get(i))) {
                count++;
            }
        }
        return count;
    }

    /**
     * @return how many of the fielders stand at this depth. Asked by name, as the engine asks it several times a ball,
     * and a predicate for each question is a call that can't be inlined
     */
    public int count(Depth depth) {
        int count = 0;
        for (int i = 0; i < positions.size(); i++) {
            if (positions.get(i).depth() == depth) {
                count++;
            }
        }
        return count;
    }

    /**
     * @return how many of the fielders stand at this depth in this zone
     */
    public int count(Zone zone, Depth depth) {
        int count = 0;
        for (int i = 0; i < positions.size(); i++) {
            Position position = positions.get(i);
            if (position.depth() == depth && position.zone() == zone) {
                count++;
            }
        }
        return count;
    }

    /**
     * @return this field with the fielder at {@code from} moved to {@code to}
     * @throws IllegalArgumentException if nobody is at {@code from}, or somebody else is already at {@code to}
     */
    public Field move(Position from, Position to) {
        if (!has(from)) {
            throw new IllegalArgumentException("Nobody is at " + from.label());
        }
        return new Field(positions.stream().map(position -> position == from ? to : position).toList());
    }
}
