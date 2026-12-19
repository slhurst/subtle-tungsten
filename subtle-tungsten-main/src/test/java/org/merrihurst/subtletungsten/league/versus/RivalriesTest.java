package org.merrihurst.subtletungsten.league.versus;

import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.model.league.Rivalry;
import org.merrihurst.subtletungsten.league.cricket.SideScore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RivalriesTest {

    private static final List<Rivalry> GEOGRAPHY = List.of(new Rivalry(1, 2, 8), new Rivalry(3, 4, 4));

    /** Twelve clubs, 1 to 12, all in Division Two next season. */
    private static final Map<Integer, Division> NEXT = next(CountyPyramid.TWO);

    private static Map<Integer, Division> next(Division division) {
        Map<Integer, Division> next = new HashMap<>();
        for (int club = 1; club <= 12; club++) {
            next.put(club, division);
        }
        return next;
    }

    /** A table with the clubs in this order from the top. */
    private static LeagueTable table(int... order) {
        List<Standing> standings = new ArrayList<>();
        for (int i = 0; i < order.length; i++) {
            standings.add(new Standing(i + 1, order[i], 0, 0, 0, 0, 0, 0, 0, 0, null));
        }
        return new LeagueTable(CountyPyramid.TWO, standings);
    }

    private static Fixture league(long id, int home, int away, CompetitionFormat format) {
        return new Fixture(id, 2027, 5, format, CountyPyramid.TWO, 0, home, away, false);
    }

    private static Fixture cup(long id, CupRound round, int home, int away) {
        return new Fixture(id, 2027, 5, CricketFormats.ONE_DAY, null, round.number(), home, away, false);
    }

    /** A result whose home side batted first and made {@code homeRuns}, the away side replying with its wickets. */
    private static FixtureResult result(Fixture fixture, Outcome outcome, int homeRuns, int awayRuns, int awayWickets) {
        return new FixtureResult(fixture.id(), outcome.classify(fixture), List.of(), "", 1,
                new ScoreSummary(new SideScore(homeRuns, 10, 300), new SideScore(awayRuns, awayWickets, 300), List.of(
                        new InningsScore(Sides.home(fixture), homeRuns, 10, 300, false, List.of(), List.of()),
                        new InningsScore(Sides.away(fixture), awayRuns, awayWickets, 300, false, List.of(),
                                List.of()))));
    }

    private static Rivalries afterQuietSeason(Rivalries rivalries, Map<Integer, Division> next) {
        return RivalryHeat.afterSeason(rivalries, GEOGRAPHY, List.of(), List.of(), List.of(), next);
    }

    @Test
    void aCareerStartsWithGeographysRivalries() {
        assertEquals(8, Rivalries.GEOGRAPHIC.strength(2, 1, GEOGRAPHY));
        assertEquals(0, Rivalries.GEOGRAPHIC.strength(1, 3, GEOGRAPHY));
        assertEquals(0, Rivalries.GEOGRAPHIC.strength(1, 1, GEOGRAPHY));
        assertEquals(GEOGRAPHY, Rivalries.GEOGRAPHIC.all(GEOGRAPHY));
    }

    @Test
    void aSavedCareerWithoutRivalriesHasGeographys() {
        assertEquals(Rivalries.GEOGRAPHIC, new Rivalries(null));
    }

    @Test
    void aPairIsListedSmallerIdFirst() {
        assertThrows(IllegalArgumentException.class, () -> new Rivalries.Heat(2, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new Rivalries.Heat(1, 1, 1));
    }

    @Test
    void aRaceAtTheTopOrBottomWarmsTheClubsInIt() {
        Rivalries after = RivalryHeat.afterSeason(Rivalries.GEOGRAPHIC, GEOGRAPHY,
                List.of(table(5, 6, 7, 8, 9, 10, 11, 12, 1, 2, 3, 4)), List.of(), List.of(), NEXT);
        // First and third were in the same race, so are rivals now; first and fourth weren't
        assertEquals(2, after.strength(5, 7, GEOGRAPHY));
        assertEquals(0, after.strength(5, 8, GEOGRAPHY));
        // So were the bottom three, among them clubs that were rivals already
        assertEquals(2, after.strength(2, 4, GEOGRAPHY));
        assertEquals(6, after.strength(3, 4, GEOGRAPHY));
        // Ninth was out of it
        assertEquals(8, after.strength(1, 2, GEOGRAPHY));
        // Mid-table was no race
        assertEquals(0, after.strength(9, 10, GEOGRAPHY));
    }

    @Test
    void aRaceKeptUpEverySeasonMakesAStrongRivalry() {
        Rivalries rivalries = Rivalries.GEOGRAPHIC;
        for (int season = 0; season < 20; season++) {
            rivalries = RivalryHeat.afterSeason(rivalries, GEOGRAPHY,
                    List.of(table(5, 6, 7, 8, 9, 10, 11, 12, 1, 2, 3, 4)),
                    List.of(), List.of(), NEXT);
        }
        assertEquals(6, rivalries.strength(5, 6, GEOGRAPHY));
        // Geography's counts on top, up to the fiercest
        assertEquals(10, rivalries.strength(3, 4, GEOGRAPHY));
    }

    @Test
    void heatFadesOnceTheRaceIsOver() {
        Rivalries rivalries = Rivalries.GEOGRAPHIC;
        for (int season = 0; season < 10; season++) {
            rivalries = RivalryHeat.afterSeason(rivalries, GEOGRAPHY,
                    List.of(table(5, 6, 7, 8, 9, 10, 11, 12, 1, 2, 3, 4)),
                    List.of(), List.of(), NEXT);
        }
        for (int season = 0; season < 20; season++) {
            rivalries = afterQuietSeason(rivalries, NEXT);
        }
        assertEquals(0, rivalries.strength(5, 6, GEOGRAPHY));
        assertEquals(4, rivalries.strength(3, 4, GEOGRAPHY));
        // So little is left that it's forgotten
        assertTrue(rivalries.heat().isEmpty());
    }

    @Test
    void closeFinishesAndLateCupTiesWarmAPair() {
        Fixture narrow = league(1, 5, 6, CricketFormats.T20);
        Fixture thrashing = league(2, 7, 8, CricketFormats.T20);
        Fixture semi = cup(3, CupRound.SEMI_FINAL, 9, 10);
        Fixture early = cup(4, CupRound.FIRST, 11, 12);
        Rivalries after = RivalryHeat.afterSeason(Rivalries.GEOGRAPHIC, GEOGRAPHY, List.of(),
                List.of(narrow, thrashing, semi, early),
                List.of(result(narrow, Outcome.HOME_WIN, 150, 140, 10), result(thrashing, Outcome.HOME_WIN, 200, 90, 10),
                        result(semi, Outcome.AWAY_WIN, 250, 251, 4), result(early, Outcome.AWAY_WIN, 100, 101, 1)),
                NEXT);
        assertEquals(1, after.strength(5, 6, GEOGRAPHY));
        assertEquals(0, after.strength(7, 8, GEOGRAPHY));
        assertEquals(1, after.strength(9, 10, GEOGRAPHY));
        // An early cup tie warms a pair a little, too little to count as a rivalry by itself
        assertEquals(0, after.strength(11, 12, GEOGRAPHY));
        assertEquals(3, after.heat().size());
    }

    @Test
    void aWinIsCloseByWicketsInHandOrRuns() {
        Fixture t20 = league(1, 5, 6, CricketFormats.T20);
        Fixture fourDay = league(2, 5, 6, CricketFormats.FOUR_DAY);
        assertTrue(RivalryHeat.close(t20, result(t20, Outcome.AWAY_WIN, 150, 151, 8)));
        assertFalse(RivalryHeat.close(t20, result(t20, Outcome.AWAY_WIN, 150, 151, 7)));
        assertTrue(RivalryHeat.close(t20, result(t20, Outcome.HOME_WIN, 150, 135, 10)));
        assertFalse(RivalryHeat.close(t20, result(t20, Outcome.HOME_WIN, 150, 134, 10)));
        assertTrue(RivalryHeat.close(fourDay, result(fourDay, Outcome.HOME_WIN, 500, 470, 10)));
        assertTrue(RivalryHeat.close(t20, result(t20, Outcome.TIE, 150, 150, 10)));
        assertFalse(RivalryHeat.close(t20, result(t20, Outcome.NO_RESULT, 150, 40, 1)));
        // A result kept without its innings can't say
        assertFalse(RivalryHeat.close(t20, new FixtureResult(1, Outcome.HOME_WIN.classify(t20), List.of(), "", 1,
                new ScoreSummary(new SideScore(150, 10, 120), new SideScore(149, 10, 120)))));
    }

    @Test
    void neighboursFarApartDriftButNeverForget() {
        Map<Integer, Division> apart = new HashMap<>(NEXT);
        apart.put(1, CountyPyramid.ONE);
        apart.put(2, CountyPyramid.FOUR);
        Rivalries rivalries = Rivalries.GEOGRAPHIC;
        for (int season = 0; season < 20; season++) {
            rivalries = afterQuietSeason(rivalries, apart);
        }
        assertEquals(6, rivalries.strength(1, 2, GEOGRAPHY));
        // One tier apart isn't far
        apart.put(2, CountyPyramid.TWO);
        assertEquals(8, afterQuietSeason(Rivalries.GEOGRAPHIC, apart).strength(1, 2, GEOGRAPHY));
    }

    @Test
    void theCupsAmateursMakeNoLastingRivals() {
        Fixture tie = cup(1, CupRound.FINAL, 5, 1001);
        Rivalries after = RivalryHeat.afterSeason(Rivalries.GEOGRAPHIC, GEOGRAPHY, List.of(), List.of(tie),
                List.of(result(tie, Outcome.HOME_WIN, 200, 100, 10)), NEXT);
        assertTrue(after.heat().isEmpty());
    }

    @Test
    void aClubsRivalsAreFiercestFirst() {
        List<Rivalry> geography = List.of(new Rivalry(1, 2, 3), new Rivalry(1, 3, 7), new Rivalry(2, 3, 9));
        assertEquals(List.of(new Rivalry(1, 3, 7), new Rivalry(1, 2, 3)), Rivalries.GEOGRAPHIC.of(1, geography));
    }
}
