package org.merrihurst.subtletungsten.model.field;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.model.field.Position.*;

class FieldTest {

    private static final Field FIELD = Field.of(FIRST_SLIP, GULLY, POINT, COVER, MID_OFF, MID_ON, MIDWICKET,
            SQUARE_LEG, LONG_LEG);

    @Test
    void orderDoesNotMatter() {
        assertEquals(FIELD, new Field(FIELD.positions().reversed()));
    }

    @Test
    void needsSixToNineDifferentPositions() {
        // As few as the smallest side allowed has left with a bowler and a keeper
        assertEquals(6, new Field(FIELD.positions().subList(0, 6)).positions().size());
        List<Position> five = FIELD.positions().subList(0, 5);
        assertThrows(IllegalArgumentException.class, () -> new Field(five));
        assertThrows(IllegalArgumentException.class, () -> Field.of(FIRST_SLIP, FIRST_SLIP, POINT, COVER, MID_OFF,
                MID_ON, MIDWICKET, SQUARE_LEG, LONG_LEG));
    }

    @Test
    void movesOneFielder() {
        Field moved = FIELD.move(GULLY, DEEP_POINT);

        assertTrue(moved.has(DEEP_POINT));
        assertFalse(moved.has(GULLY));
        assertEquals(2, moved.count(Position::isOutsideCircle));
    }

    @Test
    void countsFieldersByDepthAndZone() {
        for (Depth depth : Depth.values()) {
            assertEquals(FIELD.count(p -> p.depth() == depth), FIELD.count(depth), depth.toString());
            for (Zone zone : Zone.values()) {
                assertEquals(FIELD.count(p -> p.depth() == depth && p.zone() == zone), FIELD.count(zone, depth),
                        zone + " " + depth);
            }
        }
        assertEquals(2, FIELD.count(Depth.CLOSE));
        assertEquals(1, FIELD.count(LONG_LEG.zone(), Depth.DEEP));
    }

    @Test
    void cannotMoveNobodyOrOntoSomebody() {
        assertThrows(IllegalArgumentException.class, () -> FIELD.move(DEEP_POINT, COW_CORNER));
        assertThrows(IllegalArgumentException.class, () -> FIELD.move(GULLY, POINT));
    }
}
