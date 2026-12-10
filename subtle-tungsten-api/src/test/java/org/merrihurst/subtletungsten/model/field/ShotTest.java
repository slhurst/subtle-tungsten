package org.merrihurst.subtletungsten.model.field;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShotTest {

    @Test
    void anAngleIsWithinHalfATurnEitherWay() {
        assertThrows(IllegalArgumentException.class, () -> new Shot(181, 10, false, null));
        assertThrows(IllegalArgumentException.class, () -> new Shot(-181, 10, false, null));
        assertEquals(180, new Shot(180, 10, false, null).angle());
        assertEquals(-180, new Shot(-180, 10, false, null).angle());
    }

    @Test
    void aShotCannotGoANegativeDistance() {
        assertThrows(IllegalArgumentException.class, () -> new Shot(0, -1, false, null));
    }

    @Test
    void onlyAShotOfNoReachWentNowhere() {
        assertTrue(Shot.NOWHERE.nowhere());
        assertFalse(new Shot(0, 1, false, Position.MID_OFF).nowhere());
    }
}
