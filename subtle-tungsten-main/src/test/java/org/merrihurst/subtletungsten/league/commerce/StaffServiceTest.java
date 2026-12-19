package org.merrihurst.subtletungsten.league.commerce;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.coaches.Coaches;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StaffServiceTest {

    private static final Career START = Worlds.founded();
    private static final int CLUB = START.userClub().orElseThrow();
    private static final Division DIVISION = START.competition().divisions().get(CLUB);
    private static final StaffBudget STANDARD = StaffBudget.standard(DIVISION);
    private static final long COACHES = START.coaches().annualWages(CLUB);

    @Test
    void aNewClubSpendsTheStandardOnEveryLineButCoachingWhichPaysItsCoaches() {
        StaffService.Report report = new StaffService(null).report(START);
        assertEquals(List.of(StaffService.Kind.values()), report.lines().stream().map(StaffService.Line::kind).toList());
        for (StaffService.Line line : report.lines()) {
            boolean coaching = line.kind() == StaffService.Kind.COACHING;
            assertEquals(coaching ? COACHES : line.standard(), line.spending(), line.kind().label());
            assertEquals(coaching ? Math.max(COACHES, line.standard() * 2) : line.standard() * 2, line.most());
            assertFalse(line.effects().isEmpty());
        }
        assertEquals(STANDARD.withCoaching(COACHES).total(), report.total());
        assertTrue(report.ceiling() >= report.standardTotal());
    }

    @Test
    void theUserSetsTheLinesAndSeesWhatTheyDo() {
        StaffBudget set = new StaffBudget(0, STANDARD.medical(), STANDARD.youth(), STANDARD.groundStaff() * 2);
        Career changed = StaffService.set(START, set);
        // Coaching is what the coaches are paid, whatever is asked
        assertEquals(set.withCoaching(COACHES), changed.money().staff().get(CLUB));
        StaffService.Report report = new StaffService(null).report(changed);
        List<String> ground = report.lines().get(StaffService.Kind.GROUND_STAFF.ordinal()).effects();
        assertTrue(ground.stream().anyMatch(e -> e.contains("30% less")), ground.toString());
    }

    @Test
    void aClubWithoutCoachesSetsItsCoachingLineAsAnyOther() {
        Career uncoached = START.withCoaches(Coaches.NONE);
        assertEquals(STANDARD.withCoaching(0), StaffService.set(uncoached, STANDARD.withCoaching(0)).money().staff()
                .get(CLUB));
        assertThrows(IllegalArgumentException.class, () -> StaffService.set(uncoached,
                STANDARD.withCoaching(STANDARD.coaching() * 2 + 1)));
    }

    @Test
    void aLineCantBeBeyondTwiceItsStandard() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, () -> StaffService.set(START,
                STANDARD.withGroundStaff(STANDARD.groundStaff() * 2 + 1)));
        assertTrue(refused.getMessage().startsWith("Groundstaff"), refused.getMessage());
    }

    @Test
    void theTotalCantBeBeyondWhatTheBoardAllows() {
        long ceiling = new StaffService(null).report(START).ceiling();
        StaffBudget most = new StaffBudget(COACHES, STANDARD.medical() * 2, STANDARD.youth() * 2,
                STANDARD.groundStaff() * 2);
        if (most.total() > ceiling) {
            assertThrows(IllegalArgumentException.class, () -> StaffService.set(START, most));
        } else {
            assertEquals(most, StaffService.set(START, most).money().staff().get(CLUB));
        }
    }

    @Test
    void eachLineSaysWhatItDoes() {
        assertEquals(List.of("Pays the head, batting and bowling coaches, so it follows whom the club hires."
                        + " Better coaches bring players on faster and keep them in better form."),
                StaffService.effects(StaffService.Kind.COACHING, 1, 2, CountyPyramid.ONE));
        assertTrue(StaffService.effects(StaffService.Kind.MEDICAL, 200_000, 100_000, CountyPyramid.ONE).getFirst()
                .contains("40% less long"));
        assertEquals("Bowlers carry 20% less of a match's tiredness into the next than usual.",
                StaffService.effects(StaffService.Kind.MEDICAL, 200_000, 100_000, CountyPyramid.ONE).get(1));
        assertEquals("Bowlers carry 20% more of a match's tiredness into the next than usual.",
                StaffService.effects(StaffService.Kind.MEDICAL, 0, 100_000, CountyPyramid.ONE).get(1));
        assertEquals("Bowlers carry a match's tiredness into the next as usual.",
                StaffService.effects(StaffService.Kind.MEDICAL, 100_000, 100_000, CountyPyramid.ONE).get(1));
        assertEquals("Bowlers carry a match's tiredness into the next as usual.",
                StaffService.effects(StaffService.Kind.MEDICAL, 100_100, 100_000, CountyPyramid.ONE).get(1));
        assertEquals(List.of("The academy's winter intake is as large as usual.", "Its youngsters' potential is as usual.",
                        "With the coaching, it decides how fast the academy's youngsters grow."),
                StaffService.effects(StaffService.Kind.YOUTH, 60_000, 60_000, CountyPyramid.FOUR));
        List<String> more = StaffService.effects(StaffService.Kind.YOUTH, 150_000, 60_000, CountyPyramid.FOUR);
        assertEquals("The academy's winter intake has 1 more youngster than usual.", more.get(0));
        assertTrue(more.get(1).endsWith("higher than usual."), more.get(1));
        List<String> none = StaffService.effects(StaffService.Kind.YOUTH, 0, 60_000, CountyPyramid.FOUR);
        assertEquals("The academy's winter intake has 1 fewer youngster than usual.", none.get(0));
        assertTrue(none.get(1).endsWith("lower than usual."), none.get(1));
        assertEquals("The academy's winter intake has 2 fewer youngsters than usual.",
                StaffService.effects(StaffService.Kind.YOUTH, 0, 150_000, CountyPyramid.ONE).get(0));
        assertEquals(1, StaffService.effects(StaffService.Kind.GROUND_STAFF, 35_000, 35_000, CountyPyramid.FOUR).size());
        List<String> poor = StaffService.effects(StaffService.Kind.GROUND_STAFF, 0, 35_000, CountyPyramid.FOUR);
        assertEquals(List.of("100% of pitches have a crack or patch their type doesn't call for.",
                "Rain holds play up 30% more than usual."), poor);
    }
}
