package org.merrihurst.subtletungsten.league.squad;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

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

    private static Map<Integer, PlayerCondition> after(CompetitionFormat format, int runs, int conceded, int wickets) {
        return AfterFixture.conditions(Map.of(), PLAYERS, SquadFixtures.fixture(format),
                SquadFixtures.result(4, SquadFixtures.performance(1, 2, 2, runs, 0, 0, 0),
                        SquadFixtures.performance(2, 0, 0, 0, 120, conceded, wickets)));
    }

    @Test
    void goodPerformancesRaiseFormAndBadOnesLowerIt() {
        for (CompetitionFormat format : CompetitionFormat.values()) {
            Map<Integer, PlayerCondition> good = after(format, 200, 20, 8);
            Map<Integer, PlayerCondition> bad = after(format, 0, 220, 0);
            assertTrue(good.get(1).form() > 0 && bad.get(1).form() < 0, format.toString());
            assertTrue(good.get(2).form() > 0 && bad.get(2).form() < 0, format.toString());
        }
    }

    @Test
    void aSmallNotOutDoesNoHarm() {
        Map<Integer, PlayerCondition> conditions = AfterFixture.conditions(Map.of(), PLAYERS,
                SquadFixtures.fixture(CompetitionFormat.T20),
                SquadFixtures.result(1, SquadFixtures.performance(1, 1, 0, 2, 0, 0, 0),
                        SquadFixtures.performance(2, 0, 0, 0, 0, 0, 0)));
        assertEquals(0, conditions.get(1).form());
        assertEquals(1, conditions.get(2).appearances());
    }

    @Test
    void bowlingTiresAndRestRecovers() {
        PlayerCondition tired = after(CompetitionFormat.FOUR_DAY, 10, 50, 2).get(2);
        assertEquals(20, tired.load(), 1e-9);
        assertEquals(3, tired.asOfDay());
        assertEquals(20, tired.tiredness().workload(), 1e-9);
        assertTrue(tired.restedTo(10).load() < tired.load() / 2);
        assertEquals(tired, tired.restedTo(0));
    }

    @Test
    void aSecondFixtureAddsToTheFirst() {
        Map<Integer, PlayerCondition> first = after(CompetitionFormat.FOUR_DAY, 10, 50, 2);
        Map<Integer, PlayerCondition> second = AfterFixture.conditions(first, PLAYERS,
                SquadFixtures.fixture(CompetitionFormat.T20),
                SquadFixtures.result(1, SquadFixtures.performance(2, 0, 0, 0, 24, 30, 1)));
        assertTrue(second.get(2).load() > 20);
        assertEquals(2, second.get(2).appearances());
        assertEquals(first.get(1), second.get(1));
    }

    @Test
    void unknownPlayersAreRejected() {
        Fixture fixture = SquadFixtures.fixture(CompetitionFormat.T20);
        var result = SquadFixtures.result(1, SquadFixtures.performance(9, 0, 0, 0, 0, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> AfterFixture.conditions(Map.of(), PLAYERS, fixture, result));
    }

    @Test
    void daysFollowTheWeeksSlots() {
        Fixture semiPro = new Fixture(3, 2030, 2, CompetitionFormat.FOUR_DAY, Division.NATIONAL_NORTH, 0, 1, 2, false);
        assertEquals(11, SeasonDays.start(semiPro));
        assertEquals(14, SeasonDays.end(semiPro, 4));
        assertEquals(11, SeasonDays.end(semiPro, 0));
        assertEquals(12, SeasonDays.start(new Fixture(3, 2030, 2, CompetitionFormat.T20, Division.NATIONAL_SOUTH, 0,
                1, 2, false)));
        assertEquals(4, SeasonDays.start(SquadFixtures.fixture(CompetitionFormat.T20)));
        assertEquals(6, SeasonDays.start(SquadFixtures.fixture(CompetitionFormat.ONE_DAY)));
        assertEquals(9, SeasonDays.start(SquadFixtures.cupTie(2)));
    }

    @Test
    void matchFormStaysNearRollingFormAndWithinLimits() {
        Random random = new Random(1);
        PlayerCondition inForm = new PlayerCondition(15, 0, 0, 0, 0);
        for (int i = 0; i < 100; i++) {
            int form = inForm.matchForm(random);
            assertTrue(form > 5 && form <= 15, "form " + form);
        }
        PlayerCondition fresh = PlayerCondition.atStartOfSeason(random);
        assertEquals(0, fresh.load());
        assertTrue(fresh.fitOn(0));
    }

    @Test
    void careersAreKeptByCompetitionAndFormat() {
        var result = SquadFixtures.result(1, SquadFixtures.performance(1, 1, 1, 40, 12, 10, 2));
        Fixture league = SquadFixtures.fixture(CompetitionFormat.ONE_DAY);
        Map<Integer, CareerRecord> careers = CareerRecord.after(Map.of(), league, result);
        careers = CareerRecord.after(careers, league, result);
        careers = CareerRecord.after(careers, SquadFixtures.cupTie(1), result);
        careers = CareerRecord.after(careers, SquadFixtures.fixture(CompetitionFormat.T20), result);

        CareerRecord record = careers.get(1);
        assertEquals(4, record.total().matches());
        assertEquals(3, record.in(CompetitionFormat.ONE_DAY).matches());
        assertEquals(2, record.in(Division.ONE, CompetitionFormat.ONE_DAY).matches());
        assertEquals(1, record.inCup(CompetitionFormat.ONE_DAY).matches());
        assertEquals(40, record.total().battingAverage());
        assertEquals(50, record.total().strikeRate());
        assertEquals(5, record.total().bowlingAverage());
        assertEquals(5, record.total().economy());
        assertEquals(40, record.total().highScore());
        assertNull(CareerLine.NONE.battingAverage());
        assertNull(CareerLine.NONE.strikeRate());
        assertNull(CareerLine.NONE.bowlingAverage());
        assertNull(CareerLine.NONE.economy());
        assertFalse(record.entries().isEmpty());
    }

    @Test
    void stateSurvivesJson() {
        JsonMapper json = JsonMapper.builder().build();
        Map<Integer, PlayerCondition> conditions = after(CompetitionFormat.T20, 30, 30, 1);
        assertEquals(conditions, json.readValue(json.writeValueAsString(conditions),
                new TypeReference<Map<Integer, PlayerCondition>>() {
                }));
        Map<Integer, CareerRecord> careers = CareerRecord.after(Map.of(), SquadFixtures.cupTie(1),
                SquadFixtures.result(1, SquadFixtures.performance(1, 1, 1, 40, 12, 10, 2)));
        assertEquals(careers, json.readValue(json.writeValueAsString(careers),
                new TypeReference<Map<Integer, CareerRecord>>() {
                }));
        Selection selection = SquadSelector.select(SquadFixtures.roster(),
                SquadFixtures.fixture(CompetitionFormat.T20));
        assertEquals(selection, json.readValue(json.writeValueAsString(selection), Selection.class));
    }
}
