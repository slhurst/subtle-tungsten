package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

import java.util.Map;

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
            conditions = AfterFixture.conditions(conditions, players, SquadFixtures.fixture(CompetitionFormat.T20),
                    result);
        }

        assertEquals(3, conditions.get(1).appearances());
        assertEquals(3, conditions.get(1).captained());
        assertEquals(3, conditions.get(2).appearances());
        assertEquals(0, conditions.get(2).captained());
    }

    @Test
    void restingAndInjuryKeepTheCount() {
        PlayerCondition captain = new PlayerCondition(2, 1, 0, 0, 5, 4);

        assertEquals(4, captain.restedTo(10).captained());
        assertEquals(4, captain.injuredFor(2).captained());
    }
}
