package org.merrihurst.subtletungsten.model.league;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GroundspersonTest {

    @Test
    void aGroundspersonAgesWithinTheRangeOfSkill() {
        Groundsperson person = new Groundsperson(1, "Pat Roller", 40, 98, Optional.of(PitchType.ROAD), null);
        Groundsperson older = person.aged(103);
        assertEquals(41, older.age());
        assertEquals(Groundsperson.MAX_SKILL, older.skill());
        assertEquals(Groundsperson.MIN_SKILL, older.aged(-5).skill());
        assertEquals(Optional.of(PitchType.ROAD), older.specialism());
    }

    @Test
    void aNewGroundspersonHasNoRecordAndMayHaveNoSpecialism() {
        Groundsperson person = new Groundsperson(1, "Pat Roller", 40, 50, null, null);
        assertEquals(Groundsperson.PitchRecord.NONE, person.record());
        assertEquals(Optional.empty(), person.specialism());
        Groundsperson.PitchRecord record = new Groundsperson.PitchRecord(3, 2, 1);
        assertEquals(record, person.withRecord(record).record());
        assertThrows(IllegalArgumentException.class, () -> new Groundsperson(1, "Pat Roller", 40, 101, null, null));
    }
}
