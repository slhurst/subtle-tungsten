package org.merrihurst.career.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.motorsport.Careers;
import org.merrihurst.career.sport.Sport;
import org.merrihurst.career.world.RosterSize;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SquadSizesTest {

    @Test
    void sizesGoFromTheSideUpToTheMost() {
        assertDoesNotThrow(() -> new SquadSizes(2, 3, 3, 4, 6, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(0, 3, 3, 4, 6, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(2, 1, 3, 4, 6, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(2, 3, 2, 4, 6, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(2, 3, 3, 2, 6, 0, 3));
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(2, 3, 3, 4, 3, 0, 3));
    }

    @Test
    void homePlayersAndFullTimersFitTheSquad() {
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(2, 3, 3, 4, 6, -1, 3));
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(2, 3, 3, 4, 6, 4, 3));
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(2, 3, 3, 4, 6, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> new SquadSizes(2, 3, 3, 4, 6, 0, 7));
    }

    @Test
    void aRosterIsMadeBetweenItsBounds() {
        assertDoesNotThrow(() -> new RosterSize(4, 6, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> new RosterSize(0, 6, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> new RosterSize(4, 3, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> new RosterSize(4, 6, -1, 2));
        assertThrows(IllegalArgumentException.class, () -> new RosterSize(4, 6, 2, 1));
    }

    @Test
    void aSportsSideIsItsLineUps() {
        Sport sport = Careers.founded().sport();
        SquadSizes wrong = new SquadSizes(3, 3, 3, 4, 6, 0, 3);
        assertThrows(IllegalArgumentException.class, () -> new Sport(sport.name(),
                sport.pyramid(), sport.formats(), sport.structure(), sport.table(), sport.points(),
                sport.championship(), sport.players(), sport.conditioning(), sport.lineUp(), wrong, sport.athletes(),
                sport.statBook(), sport.glossary(), sport.coachRoles(), sport.sponsorSlots(), sport.extensions(),
                sport.weeklySteps(), sport.honours(), sport.hooks()));
    }
}
