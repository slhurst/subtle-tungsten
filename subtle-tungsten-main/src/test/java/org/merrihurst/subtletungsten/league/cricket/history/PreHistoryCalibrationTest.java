package org.merrihurst.subtletungsten.league.cricket.history;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.event.PlayedFixture;
import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.league.world.PlayerBrief;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.cricket.PlayerRole;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Plays generated sides against each other with {@link FixtureSimulator} and checks that {@link ResultOdds}, which the
 * pre-history draws its results from, gives the same odds. The sample is small to keep the build quick, so the
 * tolerances are wide; set {@code -Dcalibration.pairs=160 -Dcalibration.each=160} for the sample behind the figures in
 * {@code docs/league.md}.
 */
@Slow
class PreHistoryCalibrationTest {

    private static final int MEAN_STRENGTH = 55;
    private static final PlayerRole[] ROLES = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.WICKETKEEPER, PlayerRole.ALL_ROUNDER, PlayerRole.PACE_BOWLER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.SPINNER, PlayerRole.SPINNER};

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
    private final PlayerGenerator generator = new PlayerGenerator(CricketAthletes.INSTANCE);

    @Test
    void theOddsMatchWhatTheSimulatorPlays() {
        int pairs = Integer.getInteger("calibration.pairs", 30);
        // Each sample takes only seconds, and with 30 the short formats' 120 fixtures were too few for their
        // tolerance: an engine change that left the odds alone could still move a share past it by chance
        int each = Integer.getInteger("calibration.each", 90);
        for (CompetitionFormat format : CricketFormats.ALL) {
            // The short formats are quick to play, so they get a bigger sample than the four-day match
            int fixtures = CricketFormats.FOUR_DAY.equals(format) ? each : each * 4;
            double tolerance = CricketFormats.FOUR_DAY.equals(format) ? 0.2 : 0.1;
            for (int gap : new int[]{0, 8, 16}) {
                Map<Outcome, Double> measured = play(format, gap, pairs, fixtures);
                ResultOdds odds = ResultOdds.of(format, MEAN_STRENGTH + gap / 2.0, MEAN_STRENGTH - gap / 2.0, false, false);
                System.out.printf("CALIBRATION %-8s gap %2d  home win %.2f (%.2f)  away win %.2f (%.2f)  draw %.2f (%.2f)"
                                + "  tie %.3f (%.3f)  no result %.2f (%.2f)%n", format, gap,
                        measured.get(Outcome.HOME_WIN), odds.homeWin(), measured.get(Outcome.AWAY_WIN), odds.awayWin(),
                        measured.get(Outcome.DRAW), odds.draw(), measured.get(Outcome.TIE), odds.tie(),
                        measured.get(Outcome.NO_RESULT) + measured.get(Outcome.ABANDONED),
                        odds.noResult() + odds.abandoned());
                String where = format + " with a gap of " + gap;
                assertEquals(odds.homeWin(), measured.get(Outcome.HOME_WIN), tolerance, "Home wins, " + where);
                assertEquals(odds.awayWin(), measured.get(Outcome.AWAY_WIN), tolerance, "Away wins, " + where);
                assertEquals(odds.draw(), measured.get(Outcome.DRAW), tolerance, "Draws, " + where);
                assertEquals(odds.noResult() + odds.abandoned(),
                        measured.get(Outcome.NO_RESULT) + measured.get(Outcome.ABANDONED), 0.08, "No results, " + where);
            }
        }
    }

    /**
     * @return the share of fixtures with each outcome, between the stronger home side, at its own ground, and the
     * weaker away side
     */
    private Map<Outcome, Double> play(CompetitionFormat format, int gap, int pairs, int fixtures) {
        Random random = new Random(1_000L * format.rank() + gap);
        List<FixtureSetup> setups = new ArrayList<>();
        long id = 1;
        for (int pair = 0; pair < pairs; pair++) {
            Set<String> taken = new HashSet<>();
            FixtureSide home = side(1, MEAN_STRENGTH + gap / 2, random, taken);
            FixtureSide away = side(2, MEAN_STRENGTH - gap / 2, random, taken);
            for (int i = 0; i < Math.max(1, fixtures / pairs); i++) {
                Fixture fixture = new Fixture(id, 2000, 1, format, CountyPyramid.ONE, 0, 1, 2, false);
                setups.add(FixtureSetup.of(fixture, home, away, PitchType.BALANCED, FixtureSimulator.seedFor(7, id++))
                        .withGround(new MatchGround("Club 1's ground", Boundary.REFERENCE, OptionalLong.of(1))));
            }
        }
        Map<Outcome, Double> shares = new EnumMap<>(Outcome.class);
        for (Outcome outcome : Outcome.values()) {
            shares.put(outcome, 0.0);
        }
        Map<Long, Fixture> fixtureOf = new HashMap<>();
        setups.forEach(setup -> fixtureOf.put(setup.fixture().id(), setup.fixture()));
        for (PlayedFixture played : simulator.playAll(setups)) {
            shares.merge(Outcome.of(fixtureOf.get(played.result().fixtureId()), played.result()), 1.0 / setups.size(), Double::sum);
        }
        return shares;
    }

    private FixtureSide side(int clubId, int strength, Random random, Set<String> taken) {
        List<LeaguePlayer> xi = new ArrayList<>();
        for (PlayerRole role : ROLES) {
            xi.add(generator.generate(clubId * 100 + xi.size(),
                    new PlayerBrief(role, Nationality.ENGLISH, Region.NORTH, 27, strength), taken, random));
        }
        return new FixtureSide(clubId, "Club " + clubId, xi, null);
    }
}
