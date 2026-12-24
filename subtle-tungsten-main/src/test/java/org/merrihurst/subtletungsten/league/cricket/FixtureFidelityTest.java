package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a user's fixture shares with the same fixture simulated: its weather, pitch, coin and forms.
 */
class FixtureFidelityTest {

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());

    @Test
    void theWeatherPitchAndCoinAreThoseTheSimulationWouldFind() {
        for (CompetitionFormat format : CricketFormats.ALL) {
            for (int seed = 1; seed <= 4; seed++) {
                FixtureSetup setup = LeagueFixtures.setup(seed, format, PitchType.DUSTBOWL, 0);
                Match match = simulator.simulate(setup).match();
                String what = format + " " + seed;
                assertEquals(match.weather(), simulator.weatherOf(setup.matchType(), setup.seed()), what);
                assertEquals(match.surface(), FixtureSimulator.surfaceOf(PitchType.DUSTBOWL, setup.seed()), what);
                assertEquals(match.toss().landed(), FixtureSimulator.coinOf(setup.seed()), what);
            }
        }
    }

    @Test
    void aGroundsKeepingIsTheSameInBoth() {
        boolean changed = false;
        for (Groundkeeping keeping : List.of(Groundkeeping.of(0), Groundkeeping.of(2))) {
            for (int seed = 1; seed <= 6; seed++) {
                FixtureSetup setup = LeagueFixtures.setup(seed, CricketFormats.FOUR_DAY, PitchType.DUSTBOWL, 0)
                        .withGroundkeeping(keeping);
                Match match = simulator.simulate(setup).match();
                String what = keeping + " " + seed;
                assertEquals(match.weather(), simulator.weatherOf(setup.matchType(), keeping, setup.time(), setup.seed()), what);
                assertEquals(match.surface(),
                        FixtureSimulator.surfaceOf(PitchType.DUSTBOWL, keeping, setup.seed()), what);
                changed |= !match.surface().equals(FixtureSimulator.surfaceOf(PitchType.DUSTBOWL, setup.seed()));
            }
        }
        assertTrue(changed, "a ground kept unusually well or badly sometimes prepares a different pitch");
    }

    @Test
    void theTimeOfYearIsTheSameInBoth() {
        boolean changed = false;
        for (int seed = 1; seed <= 6; seed++) {
            FixtureSetup setup = LeagueFixtures.setup(seed, CricketFormats.FOUR_DAY, PitchType.ROAD, 0);
            FixtureSetup april = setup.at(TimeOfYear.APRIL);
            Match match = simulator.simulate(april).match();
            assertEquals(match.weather(), simulator.weatherOf(april.matchType(), april.groundkeeping(),
                    TimeOfYear.APRIL, april.seed()), "seed " + seed);
            assertEquals(match.surface(), FixtureSimulator.surfaceOf(PitchType.ROAD, april.groundkeeping(),
                    april.pitchRequest(), april.groundsperson(), TimeOfYear.APRIL, april.seed()), "seed " + seed);
            changed |= !match.weather().equals(simulator.weatherOf(setup.matchType(), setup.seed()));
        }
        assertTrue(changed, "April's weather is sometimes different");
    }

    @Test
    void aRequestedPitchIsTheSameInBoth() {
        Groundsperson groundsperson = new Groundsperson(1, "Groundsperson", 40, 80, Optional.empty(),
                Groundsperson.PitchRecord.NONE);
        PitchRequest request = PitchRequest.of(PitchType.ROAD);
        boolean changed = false;
        for (int seed = 1; seed <= 6; seed++) {
            FixtureSetup setup = LeagueFixtures.setup(seed, CricketFormats.T20, PitchType.DUSTBOWL, 0)
                    .withPitchRequest(request, groundsperson);
            Match match = simulator.simulate(setup).match();
            assertEquals(match.surface(), FixtureSimulator.surfaceOf(PitchType.DUSTBOWL, Groundkeeping.STANDARD,
                    request, groundsperson, setup.time(), setup.seed()), "seed " + seed);
            changed |= match.surface().type() == PitchType.ROAD;
        }
        assertTrue(changed, "a good groundsperson sometimes prepares the road asked for");
    }

    @Test
    void theMatchsOwnFormIsDrawnOntoWhatTheSidesCarry() {
        FixtureSetup setup = LeagueFixtures.setup(3, CricketFormats.T20, PitchType.BALANCED, 0);
        Match match = simulator.simulate(setup).match();

        List<Team> formed = FixtureSimulator.formed(setup.home().team(), setup.away().team(), setup.seed());

        assertEquals(forms(match.playerTeam()), forms(formed.get(0)));
        assertEquals(forms(match.opposingTeam()), forms(formed.get(1)));
        assertEquals(setup.matchType(), MatchType.TWENTY_OVER);
    }

    private static List<Integer> forms(Team team) {
        return team.players().stream().map(Player::form).toList();
    }
}
