package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.InjuryRisk;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.SquadFixtures;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.Map;
import java.util.Set;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InjuriesTest {
    private static final LeaguePlayer YOUNG_BATTER = SquadFixtures.batter(1, 60);
    private static final LeaguePlayer OLD_QUICK =
            SquadFixtures.player(2, 20, 70, BowlingStyle.FAST, false, 36, false);

    @Test
    void tiredOldQuicksBreakDownMost() {
        assertEquals(InjuryRisk.LOW, Injuries.ON.risk(YOUNG_BATTER, 0));
        assertEquals(InjuryRisk.MODERATE, Injuries.ON.risk(SquadFixtures.quick(3, 70), 0));
        assertEquals(InjuryRisk.HIGH, Injuries.ON.risk(OLD_QUICK, 0));
        assertEquals(InjuryRisk.VERY_HIGH, Injuries.ON.risk(OLD_QUICK, 60));
        assertTrue(Injuries.ON.chance(SquadFixtures.player(4, 20, 70, BowlingStyle.MEDIUM, false, 25, false), 0)
                > Injuries.ON.chance(SquadFixtures.spinner(5, 70), 0));
        assertEquals("Very high", InjuryRisk.VERY_HIGH.label());
    }

    @Test
    void medicalSpendingShortensLayOffs() {
        double without = 0;
        double with = 0;
        Random random = new Random(1);
        Random same = new Random(1);
        for (int i = 0; i < 1000; i++) {
            int weeks = Injuries.ON.weeksOut(0, random);
            assertTrue(weeks >= 1 && weeks <= Injuries.MAX_WEEKS);
            without += weeks;
            with += Injuries.ON.weeksOut(1_000_000, same);
        }
        assertTrue(with < without * 0.8);
    }

    @Test
    void offDrawsNothing() {
        Random random = new Random(1) {
            @Override
            protected int next(int bits) {
                throw new AssertionError("drew");
            }
        };
        assertEquals(0, Injuries.OFF.chance(OLD_QUICK, 100));
        assertEquals(0, Injuries.OFF.weeksOut(0, random));
        assertEquals(false, Injuries.OFF.injuredBowling(OLD_QUICK, new Workload.Tiredness(10, 100), random));
        Map<Integer, PlayerCondition> conditions = Map.of();
        assertSame(conditions, Injuries.OFF.afterFixture(conditions, Map.of(),
                SquadFixtures.result(1), Map.of(), random));
    }

    @Test
    void onlyThoseHurtAreGivenToACareer() {
        Map<Integer, LeaguePlayer> players = Map.of(1, YOUNG_BATTER, 2, OLD_QUICK);
        FixtureResult result = SquadFixtures.result(1, SquadFixtures.performance(1, 0, 0, 0, 0, 0, 0),
                SquadFixtures.performance(2, 0, 0, 0, 600, 0, 0));
        Map<Integer, PlayerCondition> conditions = AfterFixture.conditions(Map.of(), players,
                SquadFixtures.fixture(CricketFormats.T20), result);

        Map<Integer, PlayerCondition> hurt = Injuries.ON.hurt(conditions, players, result, Set.of(2), Map.of(),
                new Random(1));

        assertTrue(hurt.containsKey(2));
        assertTrue(hurt.get(2).fitFromDay() > conditions.get(2).fitFromDay());
        hurt.forEach((id, condition) -> assertTrue(condition.fitFromDay() > conditions.get(id).fitFromDay()));
        assertEquals(Map.of(), Injuries.OFF.hurt(conditions, players, result, Set.of(2), Map.of(), new Random(1)));
    }

    @Test
    void tiredBowlersAreHurtMoreOftenInAMatch() {
        Random random = new Random(1);
        int fresh = 0;
        int tired = 0;
        for (int i = 0; i < 100_000; i++) {
            fresh += Injuries.ON.injuredBowling(OLD_QUICK, new Workload.Tiredness(0, 0), random) ? 1 : 0;
            tired += Injuries.ON.injuredBowling(OLD_QUICK, new Workload.Tiredness(6, 0), random) ? 1 : 0;
        }
        assertTrue(fresh > 0 && tired > fresh * 2, fresh + " " + tired);
    }

    @Test
    void playersGetHurtAfterFixtures() {
        Random random = new Random(1);
        Map<Integer, LeaguePlayer> players = Map.of(2, OLD_QUICK);
        FixtureResult result = SquadFixtures.result(1, SquadFixtures.performance(2, 0, 0, 0, 600, 0, 0));
        Map<Integer, PlayerCondition> conditions = AfterFixture.conditions(Map.of(), players,
                SquadFixtures.fixture(CricketFormats.T20), result);
        int hurt = 0;
        for (int i = 0; i < 100; i++) {
            PlayerCondition condition = Injuries.ON.afterFixture(conditions, players, result, Map.of(), random).get(2);
            if (!condition.fitOn(condition.asOfDay())) {
                hurt++;
                assertTrue(condition.weeksOut(condition.asOfDay()) >= 1);
            }
        }
        assertTrue(hurt > 0 && hurt < 40, "hurt " + hurt);
    }

    @Test
    void thoseInjuredInTheMatchAreOutForAWhileAndNotDrawnForAgain() {
        Map<Integer, LeaguePlayer> players = Map.of(2, OLD_QUICK);
        FixtureResult result = SquadFixtures.result(1, SquadFixtures.performance(2, 0, 0, 0, 6, 0, 0));
        Map<Integer, PlayerCondition> conditions = AfterFixture.conditions(Map.of(), players,
                SquadFixtures.fixture(CricketFormats.T20), result);
        Random random = new Random(5);
        for (int i = 0; i < 20; i++) {
            PlayerCondition condition = Injuries.ON.afterFixture(conditions, players, result, Set.of(2),
                    Map.of(), random).get(2);
            assertTrue(condition.weeksOut(condition.asOfDay()) >= 1);
        }
        assertSame(conditions, Injuries.OFF.afterFixture(conditions, players, result, Set.of(2), Map.of(),
                random));
        // Nothing is drawn but the length of the lay-off
        Random drawn = new Random(9);
        Random counted = new Random(9);
        Injuries.ON.afterFixture(conditions, players, result, Set.of(2), Map.of(), drawn);
        Injuries.ON.weeksOut(0, counted);
        assertEquals(counted.nextLong(), drawn.nextLong());
    }

    @Test
    void theOverRiskCantBeScaledBelowZero() {
        assertThrows(IllegalArgumentException.class, () -> Injuries.withOverRiskTimes(-1));
        assertThrows(IllegalArgumentException.class, () -> Injuries.withOverRiskTimes(Double.NaN));
    }
}
