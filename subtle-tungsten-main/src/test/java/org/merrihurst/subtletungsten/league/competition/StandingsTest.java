package org.merrihurst.subtletungsten.league.competition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

/**
 * Standings are drawn up here as a race series would draw them, which is the case they have to serve besides cricket's
 * table: several entrants in each event, points by place, and two standings kept from the same results.
 */
class StandingsTest {

    /** Points for first to fifth, as a race pays them. */
    private static final int[] PAID = {10, 6, 4, 2, 1};

    private static final PointsRule BY_PLACE = (_, finish, entrant) -> finish.includes(entrant)
            && finish.status() == Classification.Status.FINISHED && finish.placeOf(entrant) <= PAID.length
            ? PAID[finish.placeOf(entrant) - 1] : 0;

    /** Drivers 1 and 2 drive for team 100, 3 and 4 for team 200, and 5 for team 300. */
    private static int teamOf(int driver) {
        return driver <= 2 ? 100 : driver <= 4 ? 200 : 300;
    }

    private final List<Standings.Counted> races = new ArrayList<>();

    private void race(int... order) {
        // An event's ids are a fixture's for now; a race has no home side, so the first two are taken for its own
        Fixture event = new Fixture(races.size(), 2027, races.size() + 1, CricketFormats.T20, CountyPyramid.ONE, 0,
                order[0], order[1], true);
        races.add(new Standings.Counted(event, Classification.finished(order)));
    }

    private static Standings of(List<Integer> entrants, List<Standings.Counted> events, PointsRule rule,
                                List<TieBreak> tieBreaks) {
        return Standings.of(entrants, events, rule, Map.of(), tieBreaks, new Random(1));
    }

    @Test
    void driversAreOrderedByThePointsTheirPlacesEarned() {
        race(1, 3, 2, 5, 4);
        race(3, 1, 4, 2, 5);
        race(1, 2, 3, 4, 5);
        Standings drivers = of(List.of(1, 2, 3, 4, 5), races, BY_PLACE, List.of());
        assertEquals(List.of(1, 3, 2, 4, 5), drivers.order());
        assertEquals(26, drivers.pointsOf(1));
    }

    @Test
    void aConstructorsStandingIsKeptFromTheSameRacesByTeam() {
        race(1, 3, 2, 5, 4);
        race(3, 4, 1, 2, 5);
        PointsRule byTeam = (event, finish, constructor) -> finish.entrants().stream()
                .filter(driver -> teamOf(driver) == constructor)
                .mapToInt(driver -> BY_PLACE.points(event, finish, driver)).sum();
        Standings constructors = of(List.of(100, 200, 300), races, byTeam, List.of());
        assertEquals(List.of(200, 100, 300), constructors.order());
        assertEquals(10 + 4 + 2 + 4, constructors.pointsOf(100));
        assertEquals(6 + 1 + 10 + 6, constructors.pointsOf(200));
    }

    @Test
    void aTieBreakSeparatesThoseLevelOnPoints() {
        race(1, 2, 3, 4, 5);
        race(3, 4, 2, 5, 1);
        race(3, 4, 5, 2, 1);
        TieBreak mostWins = TieBreak.byMost(driver -> (int) races.stream().filter(r -> r.finish().won(driver))
                .count());
        Standings drivers = of(List.of(1, 2, 3, 4, 5), races, BY_PLACE, List.of(mostWins));
        // 1 and 2 have 12 points each, and 1 has a win
        assertEquals(drivers.pointsOf(1), drivers.pointsOf(2));
        assertEquals(List.of(3, 4, 1, 2, 5), drivers.order());
    }

    @Test
    void deductedPointsComeOffBeforeTheOrder() {
        race(1, 2);
        Standings drivers = Standings.of(List.of(1, 2), races, BY_PLACE, Map.of(1, 5, 9, 3), List.of(),
                new Random(1));
        assertEquals(List.of(2, 1), drivers.order());
        assertEquals(5, drivers.pointsOf(1));
    }

    @Test
    void aHeadToHeadCountsOnlyTheEventsBetweenThoseLevel() {
        race(1, 2);
        race(3, 1);
        race(2, 3);
        // Each has 16 points; between 1 and 2 alone, 1 beat 2
        TieBreak headToHead = Standings.headToHead(races, BY_PLACE);
        assertEquals(List.of(1, 2), List.of(1, 2).stream().sorted(headToHead.among(List.of(1, 2))).toList());
    }

    @Test
    void entrantsOutsideTheStandingsArePassedOver() {
        race(9, 1, 2);
        Standings drivers = of(List.of(1, 2), races, BY_PLACE, List.of());
        assertEquals(List.of(1, 2), drivers.order());
        assertEquals(6, drivers.pointsOf(1));
    }

    @Test
    void anEntrantListedTwiceIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Standings.of(List.of(1, 1), races, BY_PLACE, Map.of(),
                List.of(), new Random(1)));
    }

    @Test
    void anEntrantNotInTheStandingsHasNoPoints() {
        Standings standings = Standings.of(List.of(1, 2), races, BY_PLACE, Map.of(), List.of(), new Random(1));
        assertThrows(IllegalArgumentException.class, () -> standings.pointsOf(3));
    }
}
