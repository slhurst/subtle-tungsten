package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.Influences;
import org.merrihurst.subtletungsten.league.cricket.LeagueFixtures;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * It's in this package to reach {@link InningsSimulator#playMatch}.
 */
class FixtureSimulatorParityTest {

    static List<CompetitionFormat> formats() {
        return CricketFormats.ALL;
    }

    @ParameterizedTest
    @MethodSource("formats")
    void withNothingAddedItPlaysAsTheSimulatorDoes(CompetitionFormat format) {
        // The ground leans to another pitch than the one drawn, to show that its leaning is switched off
        FixtureSetup setup = LeagueFixtures.setup(7, format, PitchType.DUSTBOWL, 0).withInfluences(Influences.NONE);

        List<Innings> expected = InningsSimulator.playMatch(team(setup.away()), team(setup.home()), setup.seed(),
                setup.matchType());
        List<Innings> actual = new FixtureSimulator(new RainForecast()).simulate(setup).match().inningses();

        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.get(i).getBattingTeam(), actual.get(i).getBattingTeam());
            assertEquals(expected.get(i).getOvers(), actual.get(i).getOvers());
            assertEquals(expected.get(i).getFieldChanges(), actual.get(i).getFieldChanges());
            assertEquals(expected.get(i).isDeclared(), actual.get(i).isDeclared());
            assertEquals(expected.get(i).getRollings(), actual.get(i).getRollings());
        }
    }

    private static Team team(FixtureSide side) {
        return new Team(side.xi().stream().map(Cricketer::player).toList(), side.name(), side.clubId());
    }
}
