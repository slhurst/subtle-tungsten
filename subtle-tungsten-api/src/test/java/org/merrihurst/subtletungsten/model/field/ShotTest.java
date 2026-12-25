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

    @Test
    void aShotIsOrthodoxUnlessItsKindIsGiven() {
        Shot shot = new Shot(-140, 60, true, null);
        assertEquals(ShotKind.ORTHODOX, shot.kind());
        assertEquals(new Shot(-140, 60, true, null, ShotKind.RAMP), shot.with(ShotKind.RAMP));
        assertThrows(NullPointerException.class, () -> shot.with(null));
    }

    @Test
    void aShotThatMissedStillWentNowhere() {
        assertTrue(Shot.NOWHERE.with(ShotKind.REVERSE_SWEEP).nowhere());
    }

    @Test
    void aRampToLegIsAScoop() {
        assertEquals("scoop", ShotKind.RAMP.label(true));
        assertEquals("ramp", ShotKind.RAMP.label(false));
        assertEquals("reverse sweep", ShotKind.REVERSE_SWEEP.label(false));
        assertEquals("switch hit", ShotKind.SWITCH_HIT.label(false));
    }
}
