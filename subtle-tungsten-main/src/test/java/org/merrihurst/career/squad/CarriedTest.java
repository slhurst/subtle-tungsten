package org.merrihurst.career.squad;

import org.merrihurst.subtletungsten.league.cricket.SeasonDays;
import org.merrihurst.subtletungsten.league.cricket.CricketStatBook;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.AfterFixture;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketConditioning;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.SquadSelector;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarriedTest {
    private static final LeaguePlayer BATTER = SquadFixtures.batter(1, 60);
    private static final LeaguePlayer QUICK = SquadFixtures.quick(2, 70);
    private static final Map<Integer, LeaguePlayer> PLAYERS = Map.of(1, BATTER, 2, QUICK);

    @Test
    void aRunOfScoresMakesAPlayerConfidentAndARunOfFailuresUnsure() {
        Map<Integer, PlayerCondition> good = Map.of();
        Map<Integer, PlayerCondition> bad = Map.of();
        for (int i = 0; i < 4; i++) {
            good = AfterFixture.conditions(good, PLAYERS, SquadFixtures.fixture(CricketFormats.FOUR_DAY),
                    SquadFixtures.result(4, SquadFixtures.performance(1, 2, 2, 150, 0, 0, 0)));
            bad = AfterFixture.conditions(bad, PLAYERS, SquadFixtures.fixture(CricketFormats.FOUR_DAY),
                    SquadFixtures.result(4, SquadFixtures.performance(1, 2, 2, 0, 0, 0, 0)));
        }
        assertTrue(good.get(1).confidence() > 0.5, "good " + good.get(1));
        assertTrue(bad.get(1).confidence() < -0.5, "bad " + bad.get(1));
        assertEquals(0, new PlayerCondition(0, 0, 0, 0, 0).confidence());
        assertEquals(1, new PlayerCondition(PlayerCondition.FORM_LIMIT, 0, 0, 0, 0).confidence());
        assertEquals(-0.4, new PlayerCondition(-6, 0, 0, 0, 0).confidence(), 1e-12);
    }

    private static Map<Integer, PlayerCondition> after(CompetitionFormat format, int runs, int conceded, int wickets) {
        return AfterFixture.conditions(Map.of(), PLAYERS, SquadFixtures.fixture(format),
                SquadFixtures.result(4, SquadFixtures.performance(1, 2, 2, runs, 0, 0, 0),
                        SquadFixtures.performance(2, 0, 0, 0, 120, conceded, wickets)));
    }

    @Test
    void goodPerformancesRaiseFormAndBadOnesLowerIt() {
        for (CompetitionFormat format : CricketFormats.ALL) {
            Map<Integer, PlayerCondition> good = after(format, 200, 20, 8);
            Map<Integer, PlayerCondition> bad = after(format, 0, 220, 0);
            assertTrue(good.get(1).form() > 0 && bad.get(1).form() < 0, format.toString());
            assertTrue(good.get(2).form() > 0 && bad.get(2).form() < 0, format.toString());
        }
    }

    @Test
    void aSmallNotOutDoesNoHarm() {
        Map<Integer, PlayerCondition> conditions = AfterFixture.conditions(Map.of(), PLAYERS,
                SquadFixtures.fixture(CricketFormats.T20),
                SquadFixtures.result(1, SquadFixtures.performance(1, 1, 0, 2, 0, 0, 0),
                        SquadFixtures.performance(2, 0, 0, 0, 0, 0, 0)));
        assertEquals(0, conditions.get(1).form());
        assertEquals(1, conditions.get(2).appearances());
    }

    @Test
    void bowlingTiresAndRestRecovers() {
        PlayerCondition tired = after(CricketFormats.FOUR_DAY, 10, 50, 2).get(2);
        assertEquals(20, tired.load(), 1e-9);
        assertEquals(3, tired.asOfDay());
        assertEquals(20, CricketConditioning.tiredness(tired).workload(), 1e-9);
        assertTrue(tired.restedTo(10).load() < tired.load() / 2);
        assertEquals(tired, tired.restedTo(0));
    }

    @Test
    void medicalSpendingLightensWhatAMatchLeaves() {
        var result = SquadFixtures.result(4, SquadFixtures.performance(2, 0, 0, 0, 120, 50, 2));
        Fixture fixture = SquadFixtures.fixture(CricketFormats.FOUR_DAY);
        // The performances are club 1's
        assertEquals(20, AfterFixture.conditions(Map.of(), PLAYERS, fixture, result, Map.of(1, 1.0)).get(2).load(),
                1e-9);
        assertEquals(16, AfterFixture.conditions(Map.of(), PLAYERS, fixture, result, Map.of(1, 2.0)).get(2).load(),
                1e-9);
        assertEquals(24, AfterFixture.conditions(Map.of(), PLAYERS, fixture, result, Map.of(1, 0.0)).get(2).load(),
                1e-9);
        assertEquals(16, AfterFixture.conditions(Map.of(), PLAYERS, fixture, result, Map.of(1, 9.0)).get(2).load(),
                1e-9);
    }

    @Test
    void theStandardMedicalSpendingKeepsEverything() {
        assertEquals(1.0, Medical.loadKept(1));
    }

    @Test
    void aSecondFixtureAddsToTheFirst() {
        Map<Integer, PlayerCondition> first = after(CricketFormats.FOUR_DAY, 10, 50, 2);
        Map<Integer, PlayerCondition> second = AfterFixture.conditions(first, PLAYERS,
                SquadFixtures.fixture(CricketFormats.T20),
                SquadFixtures.result(1, SquadFixtures.performance(2, 0, 0, 0, 24, 30, 1)));
        assertTrue(second.get(2).load() > 20);
        assertEquals(2, second.get(2).appearances());
        assertEquals(first.get(1), second.get(1));
    }

    @Test
    void unknownPlayersAreRejected() {
        Fixture fixture = SquadFixtures.fixture(CricketFormats.T20);
        var result = SquadFixtures.result(1, SquadFixtures.performance(9, 0, 0, 0, 0, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> AfterFixture.conditions(Map.of(), PLAYERS, fixture, result));
    }

    @Test
    void daysFollowTheWeeksSlots() {
        Fixture semiPro = new Fixture(3, 2030, 2, CricketFormats.FOUR_DAY, CountyPyramid.NATIONAL_NORTH, 0, 1, 2, false);
        assertEquals(11, SeasonDays.start(semiPro));
        assertEquals(14, SeasonDays.end(semiPro, 4));
        assertEquals(11, SeasonDays.end(semiPro, 0));
        assertEquals(12, SeasonDays.start(new Fixture(3, 2030, 2, CricketFormats.T20, CountyPyramid.NATIONAL_SOUTH, 0,
                1, 2, false)));
        assertEquals(4, SeasonDays.start(SquadFixtures.fixture(CricketFormats.T20)));
        assertEquals(6, SeasonDays.start(SquadFixtures.fixture(CricketFormats.ONE_DAY)));
        assertEquals(9, SeasonDays.start(SquadFixtures.cupTie(2)));
    }

    @Test
    void aHeadCoachLiftsTheFormOfTheDay() {
        PlayerCondition condition = new PlayerCondition(2.4, 0, 0, 0, 0);
        for (int seed = 0; seed < 20; seed++) {
            assertTrue(CricketConditioning.INSTANCE.matchForm(condition, new Random(seed), 1.5)
                    >= CricketConditioning.INSTANCE.matchForm(condition, new Random(seed)) + 1);
        }
    }

    @Test
    void matchFormStaysNearRollingFormAndWithinLimits() {
        Random random = new Random(1);
        PlayerCondition inForm = new PlayerCondition(15, 0, 0, 0, 0);
        for (int i = 0; i < 100; i++) {
            int form = CricketConditioning.INSTANCE.matchForm(inForm, random);
            assertTrue(form > 5 && form <= 15, "form " + form);
        }
        PlayerCondition fresh = CricketConditioning.INSTANCE.atStartOfSeason(random);
        assertEquals(0, fresh.load());
        assertTrue(fresh.fitOn(0));
    }

    @Test
    void careersAreKeptByCompetitionAndFormat() {
        var result = SquadFixtures.result(1, SquadFixtures.performance(1, 1, 1, 40, 12, 10, 2));
        Fixture league = SquadFixtures.fixture(CricketFormats.ONE_DAY);
        Map<Integer, CareerRecord> careers = CareerRecord.after(Map.of(), league, result, CricketStatBook.INSTANCE);
        careers = CareerRecord.after(careers, league, result, CricketStatBook.INSTANCE);
        careers = CareerRecord.after(careers, SquadFixtures.cupTie(1), result, CricketStatBook.INSTANCE);
        careers = CareerRecord.after(careers, SquadFixtures.fixture(CricketFormats.T20), result, CricketStatBook.INSTANCE);

        CareerRecord record = careers.get(1);
        assertEquals(4, record.total().matches());
        assertEquals(3, record.in(CricketFormats.ONE_DAY).matches());
        assertEquals(2, record.in(CountyPyramid.ONE, CricketFormats.ONE_DAY).matches());
        assertEquals(1, record.inCup(CricketFormats.ONE_DAY).matches());
        assertEquals(40, CricketLine.of(record.total()).battingAverage());
        assertEquals(50, CricketLine.of(record.total()).strikeRate());
        assertEquals(5, CricketLine.of(record.total()).bowlingAverage());
        assertEquals(5, CricketLine.of(record.total()).economy());
        assertEquals(40, CricketLine.of(record.total()).highScore());
        assertNull(CricketLine.NONE.battingAverage());
        assertNull(CricketLine.NONE.strikeRate());
        assertNull(CricketLine.NONE.bowlingAverage());
        assertNull(CricketLine.NONE.economy());
        assertFalse(record.entries().isEmpty());
    }

    @Test
    void addingAFixtureToTheWeeksOwnMapsComesToWhatACopyHolds() {
        var result = SquadFixtures.result(1, SquadFixtures.performance(1, 1, 1, 40, 12, 10, 2),
                SquadFixtures.performance(2, 2, 1, 5, 12, 0, 0));
        Fixture league = SquadFixtures.fixture(CricketFormats.ONE_DAY);
        Map<Integer, CareerRecord> records = new HashMap<>();
        Map<Integer, List<Accolade>> accolades = new HashMap<>();
        for (int i = 0; i < 2; i++) {
            CareerRecord.add(records, league, result, CricketStatBook.INSTANCE);
            Accolade.add(accolades, league, result, CricketStatBook.INSTANCE);
        }

        Map<Integer, CareerRecord> copied = CareerRecord.after(CareerRecord.after(Map.of(), league, result,
                CricketStatBook.INSTANCE), league, result, CricketStatBook.INSTANCE);
        assertEquals(copied, records);
        int standout = CricketStatBook.INSTANCE.standout(league, result).orElseThrow().playerId();
        Map<Integer, List<Accolade>> once = Accolade.plus(Map.of(), standout, league.season(), league.division(),
                Accolade.Kind.PLAYER_OF_THE_MATCH);
        assertEquals(Accolade.plus(once, standout, league.season(), league.division(),
                Accolade.Kind.PLAYER_OF_THE_MATCH), accolades);
        assertEquals(2, accolades.get(standout).getFirst().count());
    }

    @Test
    void eachSeasonIsKeptApartAndShownByFormat() {
        var result = SquadFixtures.result(1, SquadFixtures.performance(1, 1, 1, 40, 12, 10, 2));
        Fixture league = SquadFixtures.fixture(CricketFormats.ONE_DAY);
        Fixture nextSeason = new Fixture(9, league.season() + 1, 1, CricketFormats.ONE_DAY, CountyPyramid.TWO, 0, 1, 2,
                false);
        Map<Integer, CareerRecord> careers = CareerRecord.after(Map.of(), league, result, CricketStatBook.INSTANCE);
        careers = CareerRecord.after(careers, SquadFixtures.cupTie(1), result, CricketStatBook.INSTANCE);
        careers = CareerRecord.after(careers, SquadFixtures.fixture(CricketFormats.T20), result, CricketStatBook.INSTANCE);
        careers = CareerRecord.after(careers, nextSeason, result, CricketStatBook.INSTANCE);
        CareerRecord moved = careers.get(1).plus(nextSeason, new PlayerPerformance(1, 7, new CricketFigures(1, 0, 10,
                10, 10, 0, 0, 0, 0, 0, 0)), CricketStatBook.INSTANCE);
        CareerRecord old = new CareerRecord(List.of(new CareerRecord.Entry(0, 0, CountyPyramid.ONE,
                CricketFormats.FOUR_DAY, CricketLine.of(result.performances().getFirst()))));
        CareerRecord record = new CareerRecord(java.util.stream.Stream.concat(old.entries().stream(),
                moved.entries().stream()).toList());

        assertEquals(2, record.of(league.season()).stream().filter(e -> CricketFormats.ONE_DAY.equals(e.format()))
                .count(), "the cup and the league apart");
        List<CareerRecord.SeasonLine> seasons = record.seasons();
        assertEquals(List.of(league.season() + 1, league.season(), league.season()),
                seasons.stream().map(CareerRecord.SeasonLine::season).toList(), "latest first, without the old");
        assertEquals(List.of(1, 7), seasons.getFirst().clubIds(), "moved during the season");
        assertEquals(50, CricketLine.of(seasons.getFirst().line()).runs());
        assertEquals(List.of(CricketFormats.ONE_DAY, CricketFormats.T20),
                seasons.subList(1, 3).stream().map(CareerRecord.SeasonLine::format).toList());
        assertEquals(2, seasons.get(1).line().matches(), "league and cup together");
        assertEquals(6, record.total().matches(), "the old figures still count to the career");
    }

    @Test
    void stateSurvivesJson() {
        JsonMapper json = JsonMapper.builder().build();
        Map<Integer, PlayerCondition> conditions = after(CricketFormats.T20, 30, 30, 1);
        assertEquals(conditions, json.readValue(json.writeValueAsString(conditions),
                new TypeReference<Map<Integer, PlayerCondition>>() {
                }));
        // A career's records are a sport's lines, which the career's own mapper writes (CareerMapperTest)
        Selection selection = SquadSelector.select(SquadFixtures.roster(),
                SquadFixtures.fixture(CricketFormats.T20));
        assertEquals(selection, json.readValue(json.writeValueAsString(selection), Selection.class));
    }
}
