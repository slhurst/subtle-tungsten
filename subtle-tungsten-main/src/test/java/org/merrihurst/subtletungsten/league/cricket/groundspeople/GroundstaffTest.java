package org.merrihurst.subtletungsten.league.cricket.groundspeople;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.league.GroundspersonContract;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GroundstaffTest {

    private static Groundsperson person(int id, int skill) {
        return new Groundsperson(id, "Groundsperson " + id, 40, skill, Optional.of(PitchType.ROAD), null);
    }

    @Test
    void thePoolIsTheFreeGroundspeopleTheMostSkilledFirst() {
        Groundstaff staff = new Groundstaff(List.of(person(1, 50), person(2, 80), person(3, 90), person(4, 80)),
                List.of(new GroundspersonContract(3, 7, 10_000, 1990)));
        assertEquals(List.of(2, 4, 1), staff.pool().stream().map(Groundsperson::id).toList());
        assertEquals(10_000, staff.annualWage(7));
        assertEquals(0, staff.annualWage(8));
        assertEquals(Optional.of(person(3, 90)), staff.employedBy(7));
        assertEquals(5, staff.nextId());
        assertEquals(Groundsperson.PitchRecord.NONE, person(1, 50).record());
    }

    @Test
    void aClubHasOneGroundspersonAndAGroundspersonOneClub() {
        List<Groundsperson> people = List.of(person(1, 50), person(2, 60));
        assertThrows(IllegalArgumentException.class, () -> new Groundstaff(people, List.of(
                new GroundspersonContract(1, 7, 1, 1990), new GroundspersonContract(2, 7, 1, 1990))));
        assertThrows(IllegalArgumentException.class, () -> new Groundstaff(people, List.of(
                new GroundspersonContract(1, 7, 1, 1990), new GroundspersonContract(1, 8, 1, 1990))));
        assertThrows(IllegalArgumentException.class, () -> new Groundstaff(people, List.of(
                new GroundspersonContract(3, 7, 1, 1990))));
        assertThrows(IllegalArgumentException.class, () -> new Groundstaff(List.of(person(1, 50), person(1, 60)),
                List.of()));
        assertThrows(IllegalArgumentException.class, () -> person(1, 0));
        assertEquals(Groundstaff.NONE, new Groundstaff(null, null));
    }
}
