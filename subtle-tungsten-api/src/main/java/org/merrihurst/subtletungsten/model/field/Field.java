package org.merrihurst.subtletungsten.model.field;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Where the fielders other than the bowler and keeper stand: nine of them, or fewer for a side short of players. Two
 * fields with the same positions are equal, in whatever order they were given, because who stands where isn't part of
 * the field. A field may break the fielding restrictions, which depend on the format and phase; {@link
 * FieldRestrictions#check} says whether it does.
 *
 * @param positions from {@link #FEWEST} to {@link #SIZE} different positions, kept in the order {@link Position}
 *                  declares them
 */
public record Field(List<Position> positions) {

    /** How many fielders a full side's field places. */
    public static final int SIZE = 9;

    /** How many the smallest side that may play ({@code Team.FEWEST}) places, being all but its bowler and keeper. */
    public static final int FEWEST = 6;

    /**
     * Who a captain short of fielders does without, the first of them first: the catchers beyond the first slip, then
     * those who double up in the ring or the deep with somebody nearby, and last those no field is without. So a short
     * side gives up catches before it leaves a side of the ground open, but it soon has to do that too.
     */
    private static final List<Position> SPARED = List.of(
            // The catchers beyond the first slip
            Position.FOURTH_SLIP, Position.THIRD_SLIP, Position.LEG_SLIP, Position.LEG_GULLY, Position.SILLY_MID_ON,
            Position.SILLY_MID_OFF, Position.SILLY_POINT, Position.SHORT_LEG, Position.GULLY, Position.SECOND_SLIP,
            // Those with somebody nearby
            Position.COVER_POINT, Position.EXTRA_COVER, Position.SHORT_THIRD_MAN, Position.SQUARE_LEG,
            Position.SHORT_FINE_LEG, Position.DEEP_POINT, Position.DEEP_THIRD_MAN, Position.COW_CORNER,
            Position.LONG_OFF, Position.POINT, Position.DEEP_SQUARE_LEG,
            // Those a field is seldom without
            Position.FIRST_SLIP, Position.MID_ON, Position.LONG_LEG, Position.DEEP_COVER, Position.LONG_ON,
            Position.MIDWICKET, Position.MID_OFF, Position.DEEP_MIDWICKET, Position.COVER);

    /** Each position's place in {@link #SPARED}, worked out once, as a short side's captain asks before every over. */
    private static final Map<Position, Integer> KEPT = new EnumMap<>(Position.class);

    static {
        for (Position position : Position.values()) {
            int place = SPARED.indexOf(position);
            if (place < 0) {
                throw new IllegalStateException("Nothing says how readily a short side spares " + position);
            }
            KEPT.put(position, place);
        }
    }

    public Field {
        // Not streams, as a captain who moves a fielder makes a field before every over
        Position[] sorted = positions.toArray(new Position[0]);
        Arrays.sort(sorted);
        positions = List.of(sorted);
        boolean different = true;
        for (int i = 1; i < sorted.length; i++) {
            different &= sorted[i] != sorted[i - 1];
        }
        if (sorted.length < FEWEST || sorted.length > SIZE || !different) {
            throw new IllegalArgumentException("A field needs " + FEWEST + " to " + SIZE + " different positions: "
                    + positions);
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
     * The field as a side with only so many fielders sets it, leaving out whom it can best do without. Taking fielders
     * away never breaks a restriction, as each is a limit on how many stand somewhere.
     *
     * @param fielders how many the side has to place
     * @return this field if it has no more than that
     */
    public Field thinnedTo(int fielders) {
        if (positions.size() <= fielders) {
            return this;
        }
        List<Position> kept = new ArrayList<>(positions);
        kept.sort(Comparator.comparing(KEPT::get).reversed());
        return new Field(kept.subList(0, fielders));
    }

    /**
     * @return this field with the fielder at {@code from} moved to {@code to}
     * @throws IllegalArgumentException if nobody is at {@code from}, or somebody else is already at {@code to}
     */
    public Field move(Position from, Position to) {
        if (!has(from)) {
            throw new IllegalArgumentException("Nobody is at " + from.label());
        }
        Position[] moved = positions.toArray(new Position[0]);
        for (int i = 0; i < moved.length; i++) {
            if (moved[i] == from) {
                moved[i] = to;
            }
        }
        return new Field(Arrays.asList(moved));
    }
}
