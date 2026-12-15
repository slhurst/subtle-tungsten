package org.merrihurst.subtletungsten.league.coaches;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Coach;
import org.merrihurst.subtletungsten.model.league.CoachContract;
import org.merrihurst.subtletungsten.model.league.CoachRole;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoachesTest {
    private static final Coach HEAD = new Coach(1, "Ann Head", 45, CoachRole.HEAD, 60);
    private static final Coach BAT = new Coach(2, "Bob Bat", 40, CoachRole.BATTING, 50);
    private static final Coach FREE_BAT = new Coach(3, "Cal Bat", 40, CoachRole.BATTING, 70);
    private static final Coach FREE_BAT_TOO = new Coach(4, "Dee Bat", 40, CoachRole.BATTING, 40);

    private static Coaches coaches() {
        return new Coaches(List.of(HEAD, BAT, FREE_BAT, FREE_BAT_TOO),
                List.of(new CoachContract(1, 7, 20_000, 2030), new CoachContract(2, 7, 15_000, 2029)));
    }

    @Test
    void aClubsCoachesAreFoundByRole() {
        Coaches coaches = coaches();
        assertEquals(Optional.of(HEAD), coaches.employedBy(7, CoachRole.HEAD));
        assertEquals(Optional.of(BAT), coaches.employedBy(7, CoachRole.BATTING));
        assertEquals(Optional.empty(), coaches.employedBy(7, CoachRole.BOWLING));
        assertEquals(Optional.empty(), coaches.employedBy(8, CoachRole.HEAD));
        assertEquals(35_000, coaches.annualWages(7));
        assertTrue(coaches.employs(7));
        assertFalse(coaches.employs(8));
        assertEquals(7, coaches.contractOf(2).orElseThrow().clubId());
    }

    @Test
    void thePoolIsTheFreeCoachesOfARoleTheBestFirst() {
        assertEquals(List.of(FREE_BAT, FREE_BAT_TOO), coaches().pool(CoachRole.BATTING));
        assertEquals(List.of(), coaches().pool(CoachRole.HEAD));
        assertEquals(5, coaches().nextId());
        assertEquals(1, Coaches.NONE.nextId());
    }

    @Test
    void aClubHasOneCoachInARoleAndACoachOneClub() {
        assertThrows(IllegalArgumentException.class, () -> new Coaches(List.of(BAT, FREE_BAT),
                List.of(new CoachContract(2, 7, 1, 2030), new CoachContract(3, 7, 1, 2030))));
        assertThrows(IllegalArgumentException.class, () -> new Coaches(List.of(BAT),
                List.of(new CoachContract(2, 7, 1, 2030), new CoachContract(2, 8, 1, 2030))));
        assertThrows(IllegalArgumentException.class, () -> new Coaches(List.of(BAT),
                List.of(new CoachContract(9, 7, 1, 2030))));
        assertThrows(IllegalArgumentException.class, () -> new Coaches(List.of(BAT, BAT), List.of()));
        assertEquals(Coaches.NONE, new Coaches(null, null));
    }
}
