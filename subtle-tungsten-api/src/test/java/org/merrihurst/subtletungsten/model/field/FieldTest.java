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
    void needsNineDifferentPositions() {
        List<Position> eight = FIELD.positions().subList(0, 8);
        assertThrows(IllegalArgumentException.class, () -> new Field(eight));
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
    void cannotMoveNobodyOrOntoSomebody() {
        assertThrows(IllegalArgumentException.class, () -> FIELD.move(DEEP_POINT, COW_CORNER));
        assertThrows(IllegalArgumentException.class, () -> FIELD.move(GULLY, POINT));
    }
}
