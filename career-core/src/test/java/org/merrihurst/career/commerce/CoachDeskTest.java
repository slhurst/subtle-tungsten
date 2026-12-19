package org.merrihurst.career.commerce;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.coaches.CoachMarket;
import org.merrihurst.career.coaches.CoachRoles;
import org.merrihurst.career.coaches.Coaches;
import org.merrihurst.career.model.Coach;
import org.merrihurst.career.model.CoachRole;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Tiers;
import org.merrihurst.career.motorsport.Careers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoachDeskTest {

    private static final CoachRoles ROLES = Careers.founded().sport().coachRoles();
    /** The team manager, who keeps the drivers' form up. */
    private static final CoachRole HEAD = ROLES.head();
    /** The race engineer. */
    private static final CoachRole ENGINEER = ROLES.all().getLast();

    @Test
    void theReportHasEachRolesCoachAndPool() {
        Career career = Careers.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        CoachDesk.Report report = CoachDesk.report(career);
        assertEquals(ROLES.all(), report.posts().stream().map(CoachDesk.Post::role).toList());
        assertFalse(report.embargoed());
        for (CoachDesk.Post post : report.posts()) {
            assertEquals(career.coaches().employedBy(club, post.role()), post.current());
            assertTrue(post.severance() > 0, post.role().key());
            assertEquals(CoachMarket.typicalSkill(division), post.usualSkill());
            assertEquals(career.coaches().pool(post.role()).size(), post.pool().size());
            post.pool().forEach(c -> assertEquals(CoachMarket.demand(c.coach(), ROLES, division), c.demand()));
        }
    }

    @Test
    void aClubWithoutCoachesIsReportedAsHavingNone() {
        Career career = Careers.founded().withCoaches(Coaches.NONE);
        CoachDesk.Report report = CoachDesk.report(career);
        report.posts().forEach(p -> {
            assertTrue(p.current().isEmpty());
            assertEquals(0, p.severance());
            assertTrue(p.pool().isEmpty());
        });
    }

    @Test
    void aHireWithinTheBoardsBudgetIsMadeAndOneBeyondItRefused() {
        Career career = Careers.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        Coach free = career.coaches().pool(ENGINEER).getLast();
        long demand = CoachMarket.demand(free, ROLES, division);
        Career hired = CoachDesk.hire(career, free.id(), demand, 1);
        assertEquals(free, hired.coaches().employedBy(club, ENGINEER).orElseThrow());

        long ceiling = StaffDesk.ceiling(career, club);
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> CoachDesk.hire(career, free.id(), ceiling, 1));
        assertTrue(refused.getMessage().startsWith("The board allows"), refused.getMessage());
    }

    @Test
    void eachCoachSaysWhatTheyWouldDo() {
        assertEquals("Pace comes on as usual.", CoachDesk.effect(ROLES, ENGINEER, 50, Tiers.THIRD));
        assertEquals("Pace comes on 12% faster than usual.", CoachDesk.effect(ROLES, ENGINEER, 70, Tiers.THIRD));
        assertEquals("Racecraft comes on 6% slower than usual, and form is -0.3 a match.",
                CoachDesk.effect(ROLES, HEAD, 40, Tiers.THIRD));
        assertEquals("Racecraft comes on as usual, and form is as usual.",
                CoachDesk.effect(ROLES, HEAD, 50, Tiers.THIRD));
        assertEquals("Racecraft comes on 30% faster than usual, and form is +1.5 a match.",
                CoachDesk.effect(ROLES, HEAD, 100, Tiers.NORTH));
    }
}
