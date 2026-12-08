package org.merrihurst.subtletungsten.model.field;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class PositionTest {

    @Test
    void zonesCoverEveryAngleInFrontOfTheKeeperOnce() {
        for (int angle = -164; angle <= 164; angle++) {
            int at = angle;
            assertEquals(1, Arrays.stream(Zone.values()).filter(zone -> at >= zone.from() && at <= zone.to()).count());
        }
    }

    @Test
    void behindTheWicketIsInNoZone() {
        assertThrows(IllegalArgumentException.class, () -> Zone.at(170));
        assertThrows(IllegalArgumentException.class, () -> Zone.at(-170));
    }

    @Test
    void positionsKnowWhereTheyAre() {
        assertEquals("second slip", Position.SECOND_SLIP.label());
        assertEquals(Zone.THIRD_MAN, Position.SECOND_SLIP.zone());
        assertEquals(Depth.CLOSE, Position.SECOND_SLIP.depth());
        assertFalse(Position.SECOND_SLIP.isLegSide());
        assertTrue(Position.LONG_LEG.isBehindSquareOnLegSide());
        assertTrue(Position.LONG_LEG.isOutsideCircle());
        assertFalse(Position.SQUARE_LEG.isBehindSquareOnLegSide());
        for (Position position : Position.values()) {
            assertNotNull(position.zone());
        }
    }
}
