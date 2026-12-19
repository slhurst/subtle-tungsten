package org.merrihurst.career.commerce;


import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.coaches.Coaches;
import org.merrihurst.career.finance.StaffBudget;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Tiers;
import org.merrihurst.career.motorsport.Careers;
import org.merrihurst.career.sport.Sport;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StaffDeskTest {

    private static final Career START = Careers.founded();
    private static final int CLUB = START.userClub().orElseThrow();
    private static final Division DIVISION = START.competition().divisions().get(CLUB);
    private static final StaffBudget STANDARD = StaffBudget.standard(DIVISION);
    private static final long COACHES = START.coaches().annualWages(CLUB);
    private static final Sport SPORT = START.sport();

    @Test
    void aNewClubSpendsTheStandardOnEveryLineButCoachingWhichPaysItsCoaches() {
        StaffDesk.Report report = StaffDesk.report(START);
        assertEquals(List.of(StaffDesk.Kind.values()), report.lines().stream().map(StaffDesk.Line::kind).toList());
        for (StaffDesk.Line line : report.lines()) {
            boolean coaching = line.kind() == StaffDesk.Kind.COACHING;
            assertEquals(coaching ? COACHES : line.standard(), line.spending(), line.kind().label());
            assertEquals(coaching ? Math.max(COACHES, line.standard() * 2) : line.standard() * 2, line.most());
            assertFalse(line.effects().isEmpty());
        }
        assertEquals(STANDARD.withCoaching(COACHES).total(), report.total());
        assertTrue(report.ceiling() >= report.standardTotal());
    }

    @Test
    void theUserSetsTheLinesAndSeesWhatTheyDo() {
        StaffBudget set = new StaffBudget(0, 0, STANDARD.youth(), STANDARD.groundStaff() * 2);
        Career changed = StaffDesk.set(START, set);
        // Coaching is what the coaches are paid, whatever is asked
        assertEquals(set.withCoaching(COACHES), changed.money().staff().get(CLUB));
        StaffDesk.Report report = StaffDesk.report(changed);
        List<String> medical = report.lines().get(StaffDesk.Kind.MEDICAL.ordinal()).effects();
        assertTrue(medical.stream().anyMatch(e -> e.contains("20% more")), medical.toString());
    }

    @Test
    void aClubWithoutCoachesSetsItsCoachingLineAsAnyOther() {
        Career uncoached = START.withCoaches(Coaches.NONE);
        assertEquals(STANDARD.withCoaching(0), StaffDesk.set(uncoached, STANDARD.withCoaching(0)).money().staff()
                .get(CLUB));
        assertThrows(IllegalArgumentException.class, () -> StaffDesk.set(uncoached,
                STANDARD.withCoaching(STANDARD.coaching() * 2 + 1)));
    }

    @Test
    void aLineCantBeBeyondTwiceItsStandard() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, () -> StaffDesk.set(START,
                STANDARD.withGroundStaff(STANDARD.groundStaff() * 2 + 1)));
        assertTrue(refused.getMessage().startsWith("Groundstaff"), refused.getMessage());
    }

    @Test
    void theTotalCantBeBeyondWhatTheBoardAllows() {
        long ceiling = StaffDesk.report(START).ceiling();
        StaffBudget most = new StaffBudget(COACHES, STANDARD.medical() * 2, STANDARD.youth() * 2,
                STANDARD.groundStaff() * 2);
        if (most.total() > ceiling) {
            assertThrows(IllegalArgumentException.class, () -> StaffDesk.set(START, most));
        } else {
            assertEquals(most, StaffDesk.set(START, most).money().staff().get(CLUB));
        }
    }

    @Test
    void eachLineSaysWhatItDoesInTheSportsWords() {
        assertEquals(List.of("Pays the team manager and race engineer, so it follows whom the club hires."
                        + " Better coaches bring players on faster and keep them in better form."),
                StaffDesk.effects(StaffDesk.Kind.COACHING, 1, 2, Tiers.FIRST, SPORT));
        assertTrue(StaffDesk.effects(StaffDesk.Kind.MEDICAL, 200_000, 100_000, Tiers.FIRST, SPORT).getFirst()
                .contains("40% less long"));
        assertEquals("Drivers carry 20% less of a match's tiredness into the next than usual.",
                StaffDesk.effects(StaffDesk.Kind.MEDICAL, 200_000, 100_000, Tiers.FIRST, SPORT).get(1));
        assertEquals("Drivers carry 20% more of a match's tiredness into the next than usual.",
                StaffDesk.effects(StaffDesk.Kind.MEDICAL, 0, 100_000, Tiers.FIRST, SPORT).get(1));
        assertEquals("Drivers carry a match's tiredness into the next as usual.",
                StaffDesk.effects(StaffDesk.Kind.MEDICAL, 100_000, 100_000, Tiers.FIRST, SPORT).get(1));
        assertEquals("Drivers carry a match's tiredness into the next as usual.",
                StaffDesk.effects(StaffDesk.Kind.MEDICAL, 100_100, 100_000, Tiers.FIRST, SPORT).get(1));
        assertEquals(List.of("The academy's winter intake is as large as usual.", "Its youngsters' potential is as usual.",
                        "With the coaching, it decides how fast the academy's youngsters grow."),
                StaffDesk.effects(StaffDesk.Kind.YOUTH, 60_000, 60_000, Tiers.FOURTH, SPORT));
        List<String> more = StaffDesk.effects(StaffDesk.Kind.YOUTH, 150_000, 60_000, Tiers.FOURTH, SPORT);
        assertEquals("The academy's winter intake has 1 more youngster than usual.", more.get(0));
        assertTrue(more.get(1).endsWith("higher than usual."), more.get(1));
        List<String> none = StaffDesk.effects(StaffDesk.Kind.YOUTH, 0, 60_000, Tiers.FOURTH, SPORT);
        assertEquals("The academy's winter intake has 1 fewer youngster than usual.", none.get(0));
        assertTrue(none.get(1).endsWith("lower than usual."), none.get(1));
        assertEquals("The academy's winter intake has 2 fewer youngsters than usual.",
                StaffDesk.effects(StaffDesk.Kind.YOUTH, 0, 150_000, Tiers.FIRST, SPORT).get(0));
        // The motorsport's ground staff change nothing on the day, so they say only that
        assertEquals(List.of("They keep the club's ground in order."),
                StaffDesk.effects(StaffDesk.Kind.GROUND_STAFF, 0, 35_000, Tiers.FOURTH, SPORT));
    }
}
