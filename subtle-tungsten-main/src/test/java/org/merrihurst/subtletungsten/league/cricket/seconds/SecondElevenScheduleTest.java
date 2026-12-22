package org.merrihurst.subtletungsten.league.cricket.seconds;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Women;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecondElevenScheduleTest {

    private static Map<Integer, Division> divisions() {
        Map<Integer, Division> divisions = new HashMap<>();
        IntStream.rangeClosed(1, 12).forEach(club -> divisions.put(club, CountyPyramid.ONE));
        IntStream.rangeClosed(13, 23).forEach(club -> divisions.put(club, CountyPyramid.NATIONAL_NORTH));
        IntStream.rangeClosed(1001, 1008).forEach(club -> divisions.put(club, CountyPyramid.WOMEN_PREMIER));
        return divisions;
    }

    @Test
    void everySecondElevenMeetsEveryOtherOfItsDivisionOnce() {
        List<Fixture> fixtures = SecondElevenSchedule.of(2027, divisions());

        Set<Set<Integer>> pairs = fixtures.stream().map(f -> Set.copyOf(f.entrants())).collect(Collectors.toSet());
        assertEquals(fixtures.size(), pairs.size(), "nobody meets twice");
        assertEquals(66 + 55, fixtures.size());
        for (Fixture fixture : fixtures) {
            assertEquals(fixture.division(), divisions().get(Sides.home(fixture)));
            assertEquals(fixture.division(), divisions().get(Sides.away(fixture)));
            assertEquals(CricketFormats.ONE_DAY, fixture.format());
            assertEquals(2027, fixture.season());
        }
    }

    @Test
    void onlyTheMensClubsHaveSecondElevens() {
        assertTrue(SecondElevenSchedule.of(2027, divisions()).stream()
                .allMatch(f -> f.entrants().stream().allMatch(club -> club < 1000)));
    }

    @Test
    void aClubPlaysAtMostOnceAFortnight() {
        List<Fixture> fixtures = SecondElevenSchedule.of(2027, divisions());
        Set<Integer> weeks = Arrays.stream(SecondElevenSchedule.WEEKS).boxed().collect(Collectors.toSet());
        Map<Integer, Set<Integer>> playing = new HashMap<>();
        for (Fixture fixture : fixtures) {
            assertTrue(weeks.contains(fixture.week()), fixture.toString());
            for (int club : fixture.entrants()) {
                assertTrue(playing.computeIfAbsent(fixture.week(), _ -> new HashSet<>()).add(club),
                        club + " plays twice in week " + fixture.week());
            }
        }
        // Eleven clubs need a week off each, so each plays ten
        assertEquals(10, fixtures.stream().filter(f -> f.involves(13)).count());
    }

    @Test
    void theFixturesHaveIdsOfTheirOwn() {
        List<Fixture> fixtures = SecondElevenSchedule.of(2027, divisions());
        assertEquals(fixtures.size(), fixtures.stream().map(Fixture::id).distinct().count());
        assertTrue(fixtures.stream().allMatch(f -> f.id() >= SecondElevenSchedule.FIRST_ID
                && f.id() < Women.FIRST_FIXTURE_ID));
        Set<Long> next = SecondElevenSchedule.of(2028, divisions()).stream().map(Fixture::id)
                .collect(Collectors.toSet());
        assertTrue(fixtures.stream().noneMatch(f -> next.contains(f.id())), "nor share one with another season's");
    }

    @Test
    void homeAndAwaySwapFromOneSeasonToTheNext() {
        Map<Set<Integer>, Integer> homes = new HashMap<>();
        SecondElevenSchedule.of(2027, divisions()).forEach(f -> homes.put(Set.copyOf(f.entrants()), Sides.home(f)));
        for (Fixture fixture : SecondElevenSchedule.of(2028, divisions())) {
            assertEquals(Sides.away(fixture), homes.get(Set.copyOf(fixture.entrants())), fixture.toString());
        }
    }

    @Test
    void theSameDivisionsGiveTheSameFixtures() {
        assertEquals(SecondElevenSchedule.of(2027, divisions()), SecondElevenSchedule.of(2027, divisions()));
    }

    @Test
    void aDivisionBiggerThanTwelvePlaysItsLaterRoundsInTheOtherWeeks() {
        Map<Integer, Division> divisions = new HashMap<>();
        IntStream.rangeClosed(1, 14).forEach(club -> divisions.put(club, CountyPyramid.ONE));
        List<Fixture> fixtures = SecondElevenSchedule.of(2027, divisions);
        assertEquals(91, fixtures.size());
        Map<Integer, Set<Integer>> playing = new HashMap<>();
        for (Fixture fixture : fixtures) {
            for (int club : fixture.entrants()) {
                assertTrue(playing.computeIfAbsent(fixture.week(), _ -> new HashSet<>()).add(club));
            }
        }
        assertEquals(Set.of(3, 5), fixtures.stream().map(Fixture::week).filter(w -> w % 2 == 1)
                .collect(Collectors.toSet()));
    }

    @Test
    void aDivisionTooBigForTheSeasonIsRefused() {
        Map<Integer, Division> divisions = new HashMap<>();
        IntStream.rangeClosed(1, 22).forEach(club -> divisions.put(club, CountyPyramid.ONE));
        assertEquals(21 * 11, SecondElevenSchedule.of(2027, divisions).size());
        divisions.put(23, CountyPyramid.ONE);
        assertThrows(IllegalArgumentException.class, () -> SecondElevenSchedule.of(2027, divisions));
    }

    @Test
    void theLastSeasonsIdsStayBelowTheWomens() {
        long last = SecondElevenSchedule.of(9999, divisions()).stream().mapToLong(Fixture::id).max().orElseThrow();
        assertTrue(last < Women.FIRST_FIXTURE_ID);
    }
}
