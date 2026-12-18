package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeasonStatsTest {

    private static SeasonStats.Player player(int id, int matches, int innings, int dismissals, int runs, int faced,
                                             int balls, int conceded, int wickets, int best, Integer bestRuns) {
        return new SeasonStats.Player(id, 1, new CareerLine(matches, innings, dismissals, runs, faced, runs, balls,
                conceded, wickets, best, 0, 0, bestRuns));
    }

    private static List<Integer> ids(SeasonStats.Board board, List<SeasonStats.Player> players, int qualification) {
        return board.leaders(players, qualification, 5).stream().map(SeasonStats.Player::playerId).toList();
    }

    @Test
    void anAverageNeedsEnoughInningsAndADismissal() {
        List<SeasonStats.Player> players = List.of(
                player(1, 4, 4, 2, 100, 100, 0, 0, 0, 0, null),
                player(2, 4, 1, 1, 90, 50, 0, 0, 0, 0, null),
                player(3, 4, 4, 0, 200, 300, 0, 0, 0, 0, null),
                player(4, 4, 3, 3, 30, 60, 0, 0, 0, 0, null));
        assertEquals(List.of(1, 4), ids(SeasonStats.Board.BATTING_AVERAGE, players, 2));
        assertEquals(List.of(3, 1, 2, 4), ids(SeasonStats.Board.RUNS, players, 2));
        // Balls faced, not innings, is what a strike rate asks for
        assertEquals(List.of(2, 1, 3, 4), ids(SeasonStats.Board.STRIKE_RATE, players, 2));
    }

    @Test
    void cheaperBowlingRanksAhead() {
        List<SeasonStats.Player> players = List.of(
                player(1, 4, 0, 0, 0, 0, 120, 100, 4, 3, 20),
                player(2, 4, 0, 0, 0, 0, 120, 60, 4, 3, 12),
                player(3, 4, 0, 0, 0, 0, 6, 1, 1, 1, 1),
                player(4, 4, 0, 0, 0, 0, 120, 200, 9, 3, null));
        assertEquals(List.of(2, 4, 1), ids(SeasonStats.Board.BOWLING_AVERAGE, players, 2));
        assertEquals(List.of(2, 1, 4), ids(SeasonStats.Board.ECONOMY, players, 2));
        assertEquals(List.of(2, 1, 4, 3), ids(SeasonStats.Board.BEST_FIGURES, players, 2));
        assertEquals(List.of(4, 2, 1, 3), ids(SeasonStats.Board.WICKETS, players, 2));
    }

    @Test
    void theQualificationGrowsWithTheMatchesPlayed() {
        assertEquals(1, SeasonStats.qualification(List.of()));
        assertEquals(2, SeasonStats.qualification(List.of(player(1, 3, 0, 0, 0, 0, 0, 0, 0, 0, null))));
        assertEquals(5, SeasonStats.qualification(List.of(player(1, 40, 0, 0, 0, 0, 0, 0, 0, 0, null))));
    }

    @Test
    void bestFiguresAreTheMostWicketsThenTheFewestRuns() {
        CareerLine four = new CareerLine(1, 0, 0, 0, 0, 0, 24, 30, 4, 4, 0, 0, 30);
        CareerLine cheaper = new CareerLine(1, 0, 0, 0, 0, 0, 24, 20, 4, 4, 0, 0, 20);
        CareerLine unknown = new CareerLine(1, 0, 0, 0, 0, 0, 24, 20, 4, 4, 0, 0);
        CareerLine five = new CareerLine(1, 0, 0, 0, 0, 0, 24, 50, 5, 5, 0, 0, 50);
        assertEquals("4/20", four.plus(cheaper).bestFigures());
        assertEquals("4/20", cheaper.plus(four).bestFigures());
        assertEquals("4/30", unknown.plus(four).bestFigures());
        assertEquals("4/30", four.plus(unknown).bestFigures());
        assertEquals("5/50", cheaper.plus(five).bestFigures());
        assertEquals("4", unknown.bestFigures());
        assertEquals("-", CareerLine.NONE.bestFigures());
    }

    @Test
    void aSeasonsFiguresAreOnlyTheEntriesWanted() {
        Career founded = Worlds.founded();
        int season = founded.season();
        CareerLine one = new CareerLine(1, 1, 1, 10, 10, 10, 0, 0, 0, 0, 0, 0);
        CareerLine two = new CareerLine(2, 2, 2, 50, 40, 40, 0, 0, 0, 0, 0, 0);
        Career career = founded.withSquads(founded.squads().withRecords(Map.of(7, new CareerRecord(List.of(
                new CareerRecord.Entry(season, 3, Division.ONE, CompetitionFormat.T20, one),
                new CareerRecord.Entry(season, 4, null, CompetitionFormat.T20, two),
                new CareerRecord.Entry(season - 1, 3, Division.ONE, CompetitionFormat.T20, two))))));

        assertEquals(List.of(new SeasonStats.Player(7, 4, one.plus(two))), SeasonStats.of(career, _ -> true));
        assertEquals(List.of(new SeasonStats.Player(7, 3, one)),
                SeasonStats.of(career, e -> e.division() == Division.ONE));
        assertEquals(List.of(), SeasonStats.of(career, e -> e.division() == Division.TWO));
    }
}
