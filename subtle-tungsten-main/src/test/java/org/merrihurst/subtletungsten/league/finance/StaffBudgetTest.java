package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.league.cricket.Venues;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.league.Division;

import static org.junit.jupiter.api.Assertions.*;

class StaffBudgetTest {

    @Test
    void theStandardKeepsAGroundAsUsualAtEveryLevel() {
        for (Division division : CountyPyramid.PYRAMID.divisions()) {
            StaffBudget standard = StaffBudget.standard(division);
            assertTrue(standard.groundStaff() > 0, division.name());
            assertSame(Groundkeeping.STANDARD, Venues.groundkeeping(standard, division));
            assertEquals(StaffBudget.groundsGrant(division), standard.groundStaff());
        }
    }

    @Test
    void groundkeepingIsSpendingAgainstTheDivisionsStandard() {
        StaffBudget four = StaffBudget.standard(CountyPyramid.FOUR);
        assertEquals(2, Venues.groundkeeping(four.withGroundStaff(70_000), CountyPyramid.FOUR).reliability());
        assertEquals(0.5, Venues.groundkeeping(four.withGroundStaff(17_500), CountyPyramid.FOUR).reliability());
        // A Division Four club's budget keeps a County Championship ground poorly
        assertTrue(Venues.groundkeeping(four, CountyPyramid.ONE).reliability() < 0.2);
        assertEquals(Groundkeeping.MOST, Venues.groundkeeping(four.withGroundStaff(1_000_000), CountyPyramid.FOUR).reliability());
    }

    @Test
    void aMovedBudgetKeepsEachLinesShareOfTheStandard() {
        for (Division from : CountyPyramid.PYRAMID.divisions()) {
            for (Division to : CountyPyramid.PYRAMID.divisions()) {
                assertEquals(StaffBudget.standard(to), StaffBudget.standard(from).movedTo(from, to), from + " " + to);
            }
        }
        StaffBudget generous = StaffBudget.standard(CountyPyramid.FOUR).withGroundStaff(70_000);
        assertEquals(StaffBudget.standard(CountyPyramid.THREE).withGroundStaff(100_000),
                generous.movedTo(CountyPyramid.FOUR, CountyPyramid.THREE));
    }

    @Test
    void medicalShareIsSpendingAgainstTheDivisionsStandard() {
        for (Division division : CountyPyramid.PYRAMID.divisions()) {
            assertEquals(1.0, StaffBudget.standard(division).medicalShare(division), division.name());
        }
        assertEquals(0.5, new StaffBudget(0, 20_000, 0, 0).medicalShare(CountyPyramid.FOUR));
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
