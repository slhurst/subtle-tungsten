package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.SquadFixtures;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AfterFixtureTest {

    private static PlayerPerformance captaining(int id) {
        return new PlayerPerformance(id, 1, true, new CricketFigures(1, 1, 20, 40, 20, 0, 0, 0, 0, 0, 0));
    }

    @Test
    void theCaptainsFixturesAreCountedBesideTheirAppearances() {
        Map<Integer, LeaguePlayer> players = Map.of(1, SquadFixtures.batter(1, 60), 2, SquadFixtures.batter(2, 60));
        FixtureResult result = SquadFixtures.result(1, captaining(1), SquadFixtures.performance(2, 1, 1, 20, 0, 0, 0));
        Map<Integer, PlayerCondition> conditions = Map.of();
        for (int i = 0; i < 3; i++) {
            conditions = AfterFixture.conditions(conditions, players, SquadFixtures.fixture(CricketFormats.T20),
                    result);
        }

        assertEquals(3, conditions.get(1).appearances());
        assertEquals(3, conditions.get(1).captained());
        assertEquals(3, conditions.get(2).appearances());
        assertEquals(0, conditions.get(2).captained());
    }

    @Test
    void onlyThoseWhoPlayedAreChanged() {
        Map<Integer, LeaguePlayer> players = Map.of(1, SquadFixtures.batter(1, 60), 2, SquadFixtures.batter(2, 60));
        FixtureResult result = SquadFixtures.result(1, captaining(1));
        Map<Integer, PlayerCondition> conditions = Map.of(1, new PlayerCondition(2, 1, 0, 0, 5, 4),
                2, new PlayerCondition(-3, 0, 0, 0, 1, 0));

        Map<Integer, PlayerCondition> changes = AfterFixture.changes(conditions, players,
                SquadFixtures.fixture(CricketFormats.T20), result, Map.of());

        assertEquals(Set.of(1), changes.keySet());
        Map<Integer, PlayerCondition> all = AfterFixture.conditions(conditions, players,
                SquadFixtures.fixture(CricketFormats.T20), result);
        assertEquals(all.get(1), changes.get(1));
        assertEquals(conditions.get(2), all.get(2));
    }

    @Test
    void restingAndInjuryKeepTheCount() {
        PlayerCondition captain = new PlayerCondition(2, 1, 0, 0, 5, 4);

        assertEquals(4, captain.restedTo(10).captained());
        assertEquals(4, captain.injuredFor(2).captained());
    }
}
