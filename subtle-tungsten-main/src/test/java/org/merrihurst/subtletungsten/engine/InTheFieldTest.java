package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InTheFieldTest {

    @Test
    void asCalibratedChangesNoChance() {
        assertEquals(1.0, InTheField.AS_CALIBRATED.errors());
        assertFalse(InTheField.AS_CALIBRATED.fumbles());
        assertFalse(InTheField.AS_CALIBRATED.keeperChooses());
        assertFalse(InTheField.AS_CALIBRATED.homeBatting());
    }

    @Test
    void fieldersTireThroughASessionAndNoFurther() {
        int session = InTheField.SESSION_OVERS;
        assertEquals(1 - InTheField.TIRED_ERRORS, InTheField.of(0, session, false).errors(), 1e-9);
        assertEquals(1.0, InTheField.of(session / 2, session, false).errors(), 1e-9);
        assertEquals(1 + InTheField.TIRED_ERRORS, InTheField.of(session, session, false).errors(), 1e-9);
        assertEquals(1 + InTheField.TIRED_ERRORS, InTheField.of(session * 3, session, false).errors(), 1e-9);
    }

    @Test
    void aLimitedOversSideTiresOverItsInnings() {
        assertEquals(1.0, InTheField.of(10, 20, false).errors(), 1e-9);
        assertEquals(1 + InTheField.TIRED_ERRORS, InTheField.of(20, 20, false).errors(), 1e-9);
    }

    @Test
    void everythingIsPlayedOutsideTheCalibration() {
        InTheField field = InTheField.of(10, 20, true);
        assertTrue(field.fumbles());
        assertTrue(field.keeperChooses());
        assertTrue(field.homeBatting());
    }

    @Test
    void tirednessIsFromNothingToFull() {
        assertThrows(IllegalArgumentException.class, () -> new InTheField(-0.1, true, true, false));
        assertThrows(IllegalArgumentException.class, () -> new InTheField(1.1, true, true, false));
        assertThrows(IllegalArgumentException.class, () -> new InTheField(Double.NaN, true, true, false));
    }
}
