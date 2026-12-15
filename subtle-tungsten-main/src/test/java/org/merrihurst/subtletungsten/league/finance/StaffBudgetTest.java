package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.model.league.Division;

import static org.junit.jupiter.api.Assertions.*;

class StaffBudgetTest {

    @Test
    void theStandardKeepsAGroundAsUsualAtEveryLevel() {
        for (Division division : Division.values()) {
            StaffBudget standard = StaffBudget.standard(division);
            assertTrue(standard.groundStaff() > 0, division.name());
            assertSame(Groundkeeping.STANDARD, standard.groundkeeping(division));
            assertEquals(StaffBudget.groundsGrant(division), standard.groundStaff());
        }
    }

    @Test
    void groundkeepingIsSpendingAgainstTheDivisionsStandard() {
        StaffBudget four = StaffBudget.standard(Division.FOUR);
        assertEquals(2, four.withGroundStaff(70_000).groundkeeping(Division.FOUR).reliability());
        assertEquals(0.5, four.withGroundStaff(17_500).groundkeeping(Division.FOUR).reliability());
        // A Division Four club's budget keeps a County Championship ground poorly
        assertTrue(four.groundkeeping(Division.ONE).reliability() < 0.2);
        assertEquals(Groundkeeping.MOST, four.withGroundStaff(1_000_000).groundkeeping(Division.FOUR).reliability());
    }

    @Test
    void aMovedBudgetKeepsEachLinesShareOfTheStandard() {
        for (Division from : Division.values()) {
            for (Division to : Division.values()) {
                assertEquals(StaffBudget.standard(to), StaffBudget.standard(from).movedTo(from, to), from + " " + to);
            }
        }
        StaffBudget generous = StaffBudget.standard(Division.FOUR).withGroundStaff(70_000);
        assertEquals(StaffBudget.standard(Division.THREE).withGroundStaff(100_000),
                generous.movedTo(Division.FOUR, Division.THREE));
    }

    @Test
    void medicalShareIsSpendingAgainstTheDivisionsStandard() {
        for (Division division : Division.values()) {
            assertEquals(1.0, StaffBudget.standard(division).medicalShare(division), division.name());
        }
        assertEquals(0.5, new StaffBudget(0, 20_000, 0, 0).medicalShare(Division.FOUR));
    }

    @Test
    void theTotalIsEveryLine() {
        assertEquals(10 + 20 + 30 + 40, new StaffBudget(10, 20, 30, 40).total());
    }

    @Test
    void noLineIsBelowNothing() {
        assertThrows(IllegalArgumentException.class, () -> new StaffBudget(-1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new StaffBudget(0, -1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new StaffBudget(0, 0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new StaffBudget(0, 0, 0, -1));
    }
}
