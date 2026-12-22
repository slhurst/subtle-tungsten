package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.versus.Sides;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.career.model.*;

import java.time.DayOfWeek;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.career.competition.Leagues.ids;
import static org.merrihurst.career.competition.Leagues.pyramid;

class SeasonSchedulerTest {

    private final SeasonScheduler scheduler = new SeasonScheduler();
    private final List<Rivalry> derbies = List.of(new Rivalry(1, 2, 10), new Rivalry(49, 50, 5));

    private List<Fixture> season(long seed) {
        return scheduler.schedule(2027, pyramid(), derbies, List.of(), 100, new Random(seed));
    }

    private static String pair(Fixture fixture) {
        return Math.min(Sides.home(fixture), Sides.away(fixture)) + "-"
                + Math.max(Sides.home(fixture), Sides.away(fixture));
    }

    private static long homeMatches(List<Fixture> fixtures, int club) {
        return fixtures.stream().filter(fixture -> Sides.home(fixture) == club).count();
    }

    @Test
    void everyPairMeetsOnceInEachFormat() {
        List<Fixture> fixtures = season(1);
        // Four divisions of 12 and two regions of 11.
        assertEquals(4 * 66 * 3 + 2 * 55 * 3, fixtures.size());
        Set<String> meetings = fixtures.stream()
                .map(fixture -> pair(fixture) + fixture.format())
                .collect(Collectors.toSet());
        assertEquals(fixtures.size(), meetings.size());
        for (Fixture fixture : fixtures) {
            List<Integer> clubs = pyramid().get(fixture.division());
            assertTrue(clubs.contains(Sides.home(fixture)) && clubs.contains(Sides.away(fixture)));
        }
    }

    @Test
    void aLimitOnAFormatsRoundsLeavesTheRestOut() {
        List<Fixture> full = season(1);
        List<Fixture> cut = scheduler.schedule(2027, pyramid(), derbies, List.of(), 100, new Random(1),
                format -> CricketFormats.T20.equals(format) ? 9 : 11);
        // Two rounds fewer of T20s: six a round in a division of twelve, five in a region of eleven
        assertEquals(full.size() - 4 * 2 * 6 - 2 * 2 * 5, cut.size());
        Map<Division, Set<Integer>> weeks = cut.stream().filter(f -> CricketFormats.T20.equals(f.format()))
                .collect(Collectors.groupingBy(Fixture::division, Collectors.mapping(Fixture::week,
                        Collectors.toSet())));
        weeks.values().forEach(w -> assertEquals(9, w.size()));
        // The other formats are drawn as they were
        assertEquals(full.stream().filter(f -> !CricketFormats.T20.equals(f.format())).map(SeasonSchedulerTest::pair)
                .toList(), cut.stream().filter(f -> !CricketFormats.T20.equals(f.format()))
                .map(SeasonSchedulerTest::pair).toList());
    }

    @Test
    void aLimitNoSmallerThanTheRoundsChangesNothing() {
        assertEquals(season(4), scheduler.schedule(2027, pyramid(), derbies, List.of(), 100, new Random(4),
                _ -> 11));
    }

    @Test
    void idsCountUpInWeekOrder() {
        List<Fixture> fixtures = season(2);
        for (int i = 0; i < fixtures.size(); i++) {
            assertEquals(100 + i, fixtures.get(i).id());
            assertTrue(i == 0 || fixtures.get(i - 1).week() <= fixtures.get(i).week());
        }
    }

    @Test
    void nobodyPlaysTwiceInOneSlotAndEveryRoundIsInItsOwnWeeks() {
        List<Fixture> fixtures = season(3);
        Set<String> slots = new HashSet<>();
        for (Fixture fixture : fixtures) {
            assertTrue(CricketCalendar.leagueWeeks(fixture.format(), fixture.division().professional())
                    .contains(fixture.week()));
            String slot = fixture.format() + " " + fixture.week() + " ";
            assertTrue(slots.add(slot + Sides.home(fixture)));
            assertTrue(slots.add(slot + Sides.away(fixture)));
        }
    }

    @Test
    void theCalendarHasNoClashes() {
        for (CompetitionFormat format : CricketFormats.ALL) {
            assertEquals(11, CricketCalendar.leagueWeeks(format, true).size());
            assertEquals(11, CricketCalendar.leagueWeeks(format, false).size());
        }
        Set<Integer> midweek = new HashSet<>(CricketCalendar.leagueWeeks(CricketFormats.FOUR_DAY, true));
        for (CupRound round : CupRound.values()) {
            assertTrue(midweek.add(CricketCalendar.cupWeek(round.number())));
        }
        CricketCalendar.reserveWeeks().forEach(week -> assertTrue(midweek.add(week)));
        assertEquals(SeasonCalendar.WEEKS, midweek.size());
        List<Integer> semiProFourDay = CricketCalendar.leagueWeeks(CricketFormats.FOUR_DAY, false);
        for (CompetitionFormat format : List.of(CricketFormats.ONE_DAY, CricketFormats.T20)) {
            assertTrue(Collections.disjoint(semiProFourDay, CricketCalendar.leagueWeeks(format, false)));
        }
    }

    @Test
    void homeMatchesAreBalancedAndTheHomeSideAlternatesBetweenFormats() {
        List<Fixture> fixtures = season(4);
        for (int club : ids(1, 48)) {
            long homes = homeMatches(fixtures, club);
            assertTrue(homes == 16 || homes == 17, club + " has " + homes);
        }
        for (int club : ids(49, 70)) {
            assertEquals(15, homeMatches(fixtures, club));
        }
        for (CompetitionFormat format : CricketFormats.ALL) {
            List<Fixture> one = fixtures.stream().filter(fixture -> fixture.format() == format).toList();
            for (int club : ids(1, 48)) {
                long homes = homeMatches(one, club);
                assertTrue(homes == 5 || homes == 6, club + " has " + homes);
            }
        }
        Map<String, Integer> fourDayHome = fixtures.stream()
                .filter(fixture -> CricketFormats.FOUR_DAY.equals(fixture.format()))
                .collect(Collectors.toMap(SeasonSchedulerTest::pair, Sides::home));
        for (Fixture fixture : fixtures) {
            boolean sameGround = Sides.home(fixture) == fourDayHome.get(pair(fixture));
            assertEquals(!CricketFormats.ONE_DAY.equals(fixture.format()), sameGround);
        }
    }

    @Test
    void theHomeSideAlternatesFromOneSeasonToTheNext() {
        List<Fixture> first = season(5);
        List<Fixture> second = scheduler.schedule(2028, pyramid(), derbies, first, 5000, new Random(6));
        Set<String> before = first.stream()
                .map(fixture -> fixture.format() + " " + Sides.home(fixture) + " " + Sides.away(fixture))
                .collect(Collectors.toSet());
        for (Fixture fixture : second) {
            assertTrue(before.contains(fixture.format() + " " + Sides.away(fixture) + " " + Sides.home(fixture)),
                    fixture.toString());
        }
    }

    @Test
    void homeMatchesStayBalancedWhenADivisionChanges() {
        List<Fixture> previous = season(7);
        for (int year = 0; year < 20; year++) {
            Random random = new Random(year);
            List<Integer> clubs = new ArrayList<>(ids(1, 70));
            Collections.shuffle(clubs, random);
            // Eight stay and four arrive.
            Map<Division, List<Integer>> divisions = pyramid();
            List<Integer> changed = new ArrayList<>(ids(1, 8));
            clubs.stream().filter(club -> club > 12).limit(4).forEach(changed::add);
            divisions = Map.of(CountyPyramid.ONE, changed);
            List<Fixture> next = scheduler.schedule(2028, divisions, derbies, previous, 1, random);
            for (int club : changed) {
                long homes = homeMatches(next, club);
                assertTrue(homes == 16 || homes == 17, club + " has " + homes);
            }
        }
    }

    @Test
    void homeMatchesStayBalancedWhateverLastSeasonSaid() {
        // Last season the lower id was always at home, so swapping would leave the highest id at home to everyone.
        List<Fixture> lopsided = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            for (int j = i + 1; j <= 12; j++) {
                lopsided.add(new Fixture(lopsided.size(), 2026, 1, CricketFormats.FOUR_DAY, CountyPyramid.ONE, 0, i, j,
                        false));
            }
        }
        lopsided.add(new Fixture(999, 2026, 3, CricketFormats.ONE_DAY, null, 1, 2, 1, false));
        List<Fixture> next = scheduler.schedule(2027, Map.of(CountyPyramid.ONE, ids(1, 12)), List.of(), lopsided, 1,
                new Random(1));
        for (int club : ids(1, 12)) {
            long homes = homeMatches(next, club);
            assertTrue(homes == 16 || homes == 17, club + " has " + homes);
        }
    }

    @Test
    void derbiesFallOnHolidayWeekends() {
        for (int seed = 0; seed < 10; seed++) {
            for (Fixture fixture : season(seed)) {
                // The National League's four-day weeks have no holiday among them.
                boolean semiProFourDay = !fixture.division().professional()
                        && CricketFormats.FOUR_DAY.equals(fixture.format());
                if (!semiProFourDay && derbies.stream()
                        .anyMatch(rivalry -> rivalry.between(Sides.home(fixture), Sides.away(fixture)))) {
                    assertTrue(CricketCalendar.holidayWeeks().contains(fixture.week()), fixture.toString());
                }
            }
        }
    }

    @Test
    void theSameSeedGivesTheSameSeason() {
        assertEquals(season(8), season(8));
        assertNotEquals(season(8), season(9));
    }

    @Test
    void aDivisionHoldsNoMoreThanTwelve() {
        Map<Division, List<Integer>> divisions = Map.of(CountyPyramid.ONE, ids(1, 13));
        assertThrows(IllegalArgumentException.class,
                () -> scheduler.schedule(2027, divisions, List.of(), List.of(), 1, new Random(1)));
    }

    @Test
    void theNationalLeaguePlaysAtWeekends() {
        Fixture fourDay = new Fixture(1, 2027, 2, CricketFormats.FOUR_DAY, CountyPyramid.ONE, 0, 1, 2, false);
        Fixture t20 = new Fixture(2, 2027, 8, CricketFormats.T20, CountyPyramid.ONE, 0, 1, 2, false);
        Fixture oneDay = new Fixture(3, 2027, 1, CricketFormats.ONE_DAY, CountyPyramid.ONE, 0, 1, 2, false);
        Fixture cup = new Fixture(4, 2027, 3, CricketFormats.ONE_DAY, null, 1, 1, 2, false);
        assertEquals(DayOfWeek.MONDAY, CricketCalendar.matchDays(fourDay, true).first());
        assertEquals(DayOfWeek.FRIDAY, CricketCalendar.matchDays(fourDay, false).first());
        assertEquals(4, CricketCalendar.matchDays(fourDay, false).days());
        assertEquals(DayOfWeek.FRIDAY, CricketCalendar.matchDays(t20, true).first());
        assertEquals(DayOfWeek.SATURDAY, CricketCalendar.matchDays(t20, false).first());
        assertTrue(CricketCalendar.matchDays(t20, false).evening());
        assertEquals(DayOfWeek.SUNDAY, CricketCalendar.matchDays(oneDay, true).first());
        assertEquals(DayOfWeek.WEDNESDAY, CricketCalendar.matchDays(cup, false).first());
    }
}
