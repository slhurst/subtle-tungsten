package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.league.cricket.PointsSystem;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A table of races, with a sport's own tie-break and column, to show that a table knows nothing of cricket.
 */
class TableRulesTest {

    /** A race series' column: how many races each entrant finished on the podium. */
    private record Podiums(int count) implements Standing.Detail {
    }

    /** Separates entrants level on points by podiums, as a race series might, and shows them. */
    private static final TableRules BY_PODIUMS = (clubIds, events, points) -> {
        java.util.Map<Integer, Integer> podiums = new java.util.HashMap<>();
        clubIds.forEach(club -> podiums.put(club, 0));
        for (TableRules.Counted counted : events) {
            List<List<Integer>> places = counted.result().classification().places();
            places.stream().limit(3).flatMap(List::stream).forEach(club -> podiums.merge(club, 1, Integer::sum));
        }
        return new TableRules.Counting() {
            @Override
            public List<TieBreak> tieBreaks() {
                return List.of(TieBreak.byMost(podiums::get));
            }

            @Override
            public Standing.Detail detail(int clubId) {
                return new Podiums(podiums.get(clubId));
            }
        };
    };

    private static Fixture race(long id, int... field) {
        return new Fixture(id, 2000, (int) id, CricketFormats.T20, CountyPyramid.ONE, 0,
                java.util.Arrays.stream(field).boxed().toList(), false);
    }

    /** A race's own detail, which the table never opens. */
    private record Laps(int count) implements FixtureResult.Detail {
    }

    private static FixtureResult result(long id, int... order) {
        return new FixtureResult(id, Classification.finished(order), List.of(), "", 1, new Laps(50));
    }

    @Test
    void aFieldOfAnySizeIsCountedWithTheSportsOwnColumns() {
        List<Fixture> races = List.of(race(1, 1, 2, 3, 4), race(2, 1, 2, 3, 4));
        List<FixtureResult> results = List.of(result(1, 4, 3, 2, 1), result(2, 3, 4, 1, 2));
        LeagueTable table = LeagueTable.of(CountyPyramid.ONE, List.of(1, 2, 3, 4), races, results, List.of(),
                PointsSystem.STANDARD, BY_PODIUMS, new Random(1));
        for (Standing standing : table.standings()) {
            assertEquals(2, standing.played());
        }
        assertEquals(new Podiums(2), table.standingOf(3).detail());
        assertEquals(new Podiums(1), table.standingOf(2).detail());
        assertEquals(1, table.standingOf(4).won());
        assertEquals(1, table.standingOf(3).won());
    }

    @Test
    void entrantsLevelOnPointsGoByTheSportsTieBreaks() {
        // With no points given at all, the order is the sport's tie-break, podiums, and the one off it is last
        List<Fixture> races = List.of(race(1, 1, 2, 3, 4));
        List<FixtureResult> results = List.of(result(1, 2, 3, 4, 1));
        LeagueTable table = LeagueTable.of(CountyPyramid.ONE, List.of(1, 2, 3, 4), races, results, List.of(),
                (event, finish, entrant) -> 0, BY_PODIUMS, new Random(1));
        assertEquals(1, table.clubIds().getLast());
        assertEquals(List.of(2, 3, 4), table.clubIds().subList(0, 3).stream().sorted(Comparator.naturalOrder())
                .toList());
    }
}
