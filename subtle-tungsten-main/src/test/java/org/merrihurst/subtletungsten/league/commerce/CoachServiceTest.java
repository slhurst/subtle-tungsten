package org.merrihurst.subtletungsten.league.commerce;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.coaches.CoachMarket;
import org.merrihurst.subtletungsten.league.coaches.Coaches;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.league.Coach;
import org.merrihurst.subtletungsten.model.league.CoachRole;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoachServiceTest {

    @Test
    void theReportHasEachRolesCoachAndPool() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        CoachService.Report report = CoachService.report(career);
        assertEquals(List.of(CoachRole.values()), report.posts().stream().map(CoachService.Post::role).toList());
        assertFalse(report.embargoed());
        for (CoachService.Post post : report.posts()) {
            assertEquals(career.coaches().employedBy(club, post.role()), post.current());
            assertTrue(post.severance() > 0, post.role().name());
            assertEquals(CoachMarket.typicalSkill(division), post.usualSkill());
            assertEquals(career.coaches().pool(post.role()).size(), post.pool().size());
            post.pool().forEach(c -> assertEquals(CoachMarket.demand(c.coach(), division), c.demand()));
        }
    }

    @Test
    void aClubWithoutCoachesIsReportedAsHavingNone() {
        Career career = Worlds.founded().withCoaches(Coaches.NONE);
        CoachService.Report report = CoachService.report(career);
        report.posts().forEach(p -> {
            assertTrue(p.current().isEmpty());
            assertEquals(0, p.severance());
            assertTrue(p.pool().isEmpty());
        });
    }

    @Test
    void aHireWithinTheBoardsBudgetIsMadeAndOneBeyondItRefused() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        Coach free = career.coaches().pool(CoachRole.BOWLING).getLast();
        long demand = CoachMarket.demand(free, division);
        Career hired = CoachService.hire(career, free.id(), demand, 1);
        assertEquals(free, hired.coaches().employedBy(club, CoachRole.BOWLING).orElseThrow());

        long ceiling = StaffService.ceiling(career, club);
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> CoachService.hire(career, free.id(), ceiling, 1));
        assertTrue(refused.getMessage().startsWith("The board allows"), refused.getMessage());
    }

    @Test
    void eachCoachSaysWhatTheyWouldDo() {
        assertEquals("Batting comes on as usual.", CoachService.effect(CoachRole.BATTING, 50, CountyPyramid.THREE));
        assertEquals("Bowling comes on 12% faster than usual.",
                CoachService.effect(CoachRole.BOWLING, 70, CountyPyramid.THREE));
        assertEquals("Fielding and keeping come on 6% slower than usual, and form is -0.3 a match.",
                CoachService.effect(CoachRole.HEAD, 40, CountyPyramid.THREE));
        assertEquals("Fielding and keeping come on as usual, and form is as usual.",
                CoachService.effect(CoachRole.HEAD, 50, CountyPyramid.THREE));
        assertEquals("Fielding and keeping come on 30% faster than usual, and form is +1.5 a match.",
                CoachService.effect(CoachRole.HEAD, 100, CountyPyramid.NATIONAL_NORTH));
    }
}
