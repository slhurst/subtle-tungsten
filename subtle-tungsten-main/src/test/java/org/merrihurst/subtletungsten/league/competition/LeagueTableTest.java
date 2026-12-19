package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.league.cricket.PointsSystem;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketTable;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.SideScore;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.league.*;
import org.merrihurst.subtletungsten.persistence.Divisions;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.league.cricket.CricketFormats.*;
import static org.merrihurst.subtletungsten.league.versus.Outcome.*;

class LeagueTableTest {

    private final List<Fixture> fixtures = new ArrayList<>();
    private final List<FixtureResult> results = new ArrayList<>();

    private void play(CompetitionFormat format, int home, int away, Outcome outcome) {
        play(format, home, away, outcome, new SideScore(0, 0, 0), new SideScore(0, 0, 0));
    }

    private void play(CompetitionFormat format, int home, int away, Outcome outcome, SideScore homeScore,
                      SideScore awayScore) {
        long id = fixtures.size();
        fixtures.add(new Fixture(id, 2027, 1, format, CountyPyramid.ONE, 0, home, away, false));
        results.add(new FixtureResult(id, outcome.between(home, away), List.of(), "", 1,
                new ScoreSummary(homeScore, awayScore)));
    }

    private LeagueTable table(List<Integer> clubs, PointsDeduction... deductions) {
        return LeagueTable.of(CountyPyramid.ONE, clubs, fixtures, results, List.of(deductions), PointsSystem.STANDARD,
                CricketTable.RULES, new Random(1));
    }

    @Test
    void eachFormatPaysItsOwnPoints() {
        play(FOUR_DAY, 1, 2, HOME_WIN);
        play(FOUR_DAY, 1, 3, TIE);
        play(FOUR_DAY, 1, 4, DRAW);
        play(FOUR_DAY, 1, 5, ABANDONED);
        play(ONE_DAY, 6, 7, AWAY_WIN);
        play(ONE_DAY, 6, 8, TIE);
        play(ONE_DAY, 6, 9, NO_RESULT);
        play(ONE_DAY, 6, 10, ABANDONED);
        play(T20, 11, 12, HOME_WIN);
        play(T20, 11, 13, TIE);
        play(T20, 11, 14, NO_RESULT);
        LeagueTable table = table(Leagues.ids(1, 14));
        assertEquals(12 + 6 + 4 + 2, table.standingOf(1).points());
        assertEquals(3 + 3 + 3, table.standingOf(6).points());
        assertEquals(6, table.standingOf(7).points());
        assertEquals(5 + 3 + 2, table.standingOf(11).points());
        Standing first = table.standingOf(1);
        assertEquals(1, first.position());
        assertEquals(4, first.played());
        assertEquals(1, first.won());
        assertEquals(1, CricketTable.Row.of(first).fourDayWins());
        assertEquals(1, first.tied());
        assertEquals(1, first.drawn());
        assertEquals(1, first.noResult());
        assertEquals(1, table.standingOf(2).lost());
        assertEquals(1, table.clubIds().getFirst());
    }

    @Test
    void deductionsComeOffThePoints() {
        play(FOUR_DAY, 1, 2, HOME_WIN);
        play(T20, 2, 1, HOME_WIN);
        LeagueTable table = table(List.of(1, 2), PointsDeduction.administration(1),
                new PointsDeduction(99, 5, "Not here"));
        assertEquals(List.of(2, 1), table.clubIds());
        assertEquals(0, table.standingOf(1).points());
        assertEquals(12, table.standingOf(1).deducted());
        assertThrows(IllegalArgumentException.class, () -> new PointsDeduction(1, -1, "Bonus"));
        assertThrows(IllegalArgumentException.class, () -> table.standingOf(3));
    }

    @Test
    void onlyPlayedFixturesOfTheDivisionCount() {
        play(FOUR_DAY, 1, 2, HOME_WIN);
        play(FOUR_DAY, 3, 1, HOME_WIN);
        fixtures.add(new Fixture(50, 2027, 1, T20, CountyPyramid.ONE, 0, 2, 1, false));
        fixtures.add(new Fixture(51, 2027, 1, ONE_DAY, null, 1, 2, 1, false));
        results.add(new FixtureResult(51, HOME_WIN.between(2, 1), List.of(), "", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE)));
        LeagueTable table = table(List.of(1, 2));
        assertEquals(1, table.standingOf(1).played());
        assertEquals(1, table.standingOf(2).played());
    }

    @Test
    void levelOnPointsTheClubWithMoreWinsLeads() {
        // Both have 12: one four-day win against three T20 wins.
        play(FOUR_DAY, 1, 3, HOME_WIN);
        play(T20, 2, 3, HOME_WIN);
        play(T20, 2, 4, HOME_WIN);
        play(T20, 2, 5, HOME_WIN);
        assertEquals(2, table(Leagues.ids(1, 5)).clubIds().getFirst());
    }

    @Test
    void thenTheClubWithMoreFourDayWins() {
        // Both finish on 10 points from two wins: club 2 has a four-day one, and has had 6 points taken off.
        play(ONE_DAY, 1, 3, HOME_WIN);
        play(T20, 1, 4, HOME_WIN);
        play(FOUR_DAY, 2, 3, HOME_WIN);
        play(T20, 2, 4, HOME_WIN);
        LeagueTable table = table(Leagues.ids(1, 4), new PointsDeduction(2, 6, "Test"));
        assertEquals(table.standingOf(1).points(), table.standingOf(2).points());
        assertEquals(List.of(2, 1), table.clubIds().subList(0, 2));
    }

    @Test
    void thenTheResultsBetweenThem() {
        for (int winner : List.of(1, 2)) {
            fixtures.clear();
            results.clear();
            int loser = 3 - winner;
            play(ONE_DAY, winner, loser, HOME_WIN);
            play(ONE_DAY, loser, 3, HOME_WIN);
            assertEquals(List.of(winner, loser), table(List.of(1, 2, 3)).clubIds().subList(0, 2));
        }
    }

    @Test
    void thenNetRunRate() {
        for (int quicker : List.of(1, 2)) {
            fixtures.clear();
            results.clear();
            play(ONE_DAY, quicker, 3, HOME_WIN, new SideScore(300, 5, 300), new SideScore(100, 10, 300));
            play(ONE_DAY, 3 - quicker, 4, HOME_WIN, new SideScore(200, 5, 300), new SideScore(190, 10, 300));
            // A washed-out innings doesn't count towards the rate.
            play(T20, quicker, 4, NO_RESULT, new SideScore(1, 0, 60), SideScore.NONE);
            play(T20, 3 - quicker, 3, NO_RESULT, new SideScore(90, 0, 30), SideScore.NONE);
            LeagueTable table = table(List.of(1, 2, 3, 4));
            assertEquals(List.of(quicker, 3 - quicker), table.clubIds().subList(0, 2));
            assertEquals(4.0, CricketTable.Row.of(table.standingOf(quicker)).netRunRate(), 1e-9);
        }
    }

    @Test
    void noResultAndAbandonedMatchesLeaveNetRunRateAlone() {
        play(T20, 1, 2, NO_RESULT, new SideScore(150, 3, 100), new SideScore(20, 1, 20));
        play(ONE_DAY, 1, 2, ABANDONED, new SideScore(50, 0, 60), new SideScore(0, 0, 0));
        LeagueTable table = table(List.of(1, 2));
        assertNull(CricketTable.Row.of(table.standingOf(1)).netRunRate());
        assertNull(CricketTable.Row.of(table.standingOf(2)).netRunRate());
        play(ONE_DAY, 1, 2, HOME_WIN, new SideScore(240, 6, 300), new SideScore(120, 10, 300));
        assertEquals(2.4, CricketTable.Row.of(table().standingOf(1)).netRunRate(), 1e-9);
    }

    private LeagueTable table() {
        return table(List.of(1, 2));
    }

    @Test
    void lotsDecideWhatNothingElseCanAndStayPut() {
        Set<List<Integer>> orders = new HashSet<>();
        for (int seed = 0; seed < 20; seed++) {
            LeagueTable table = LeagueTable.of(CountyPyramid.ONE, List.of(3, 1, 2), List.of(), List.of(), List.of(),
                    PointsSystem.STANDARD, CricketTable.RULES, new Random(seed));
            assertEquals(table, LeagueTable.of(CountyPyramid.ONE, List.of(1, 2, 3), List.of(), List.of(), List.of(),
                    PointsSystem.STANDARD, CricketTable.RULES, new Random(seed)));
            assertNull(CricketTable.Row.of(table.standings().getFirst()).netRunRate());
            orders.add(table.clubIds());
        }
        assertTrue(orders.size() > 1);
    }

    @Test
    void aResultThatIsntTheFixturesIsRefused() {
        fixtures.add(new Fixture(0, 2027, 1, T20, CountyPyramid.ONE, 0, 1, 2, false));
        results.add(new FixtureResult(0, HOME_WIN.between(3, 4), List.of(), "", 1,
                new ScoreSummary(SideScore.NONE, SideScore.NONE)));
        assertThrows(IllegalArgumentException.class, () -> table(List.of(1, 2)));
    }

    @Test
    void anUnfinishedMatchIsADrawOnlyInAFormatThatHasThem() {
        // A result keeps only that the match wasn't finished, and the format says what that's called
        play(ONE_DAY, 1, 2, DRAW);
        play(FOUR_DAY, 1, 2, NO_RESULT);
        LeagueTable table = table(List.of(1, 2));
        assertEquals(1, table.standingOf(1).noResult());
        assertEquals(1, table.standingOf(1).drawn());
    }

    @Test
    void survivesBeingSaved() {
        play(ONE_DAY, 1, 2, HOME_WIN, new SideScore(10, 0, 6), new SideScore(5, 0, 6));
        LeagueTable table = table(List.of(1, 2));
        // A sport's columns are saved as its own type, as a save maps a result's detail
        JsonMapper json = JsonMapper.builder().addModule(Divisions.module(CountyPyramid.PYRAMID)).addModule(new SimpleModule()
                .addAbstractTypeMapping(Standing.Detail.class, CricketTable.Row.class)).build();
        assertEquals(table, json.readValue(json.writeValueAsString(table), LeagueTable.class));
    }
}
