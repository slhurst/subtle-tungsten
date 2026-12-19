package org.merrihurst.subtletungsten.league.history;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Plays sides of the same strength against each other at one side's ground, each side at home as often as the other,
 * and prints the home side's share of the matches with a winner in each format, which {@link MatchMinds#homeEdge} is
 * tuned to bring to {@link MatchMinds#HOME_SHARE}. Swapping the ground cancels out whichever of a pair is the better side. The
 * sample is small to keep the build quick, so the tolerance is wide; set {@code -Dcalibration.home=1200} for the
 * sample the edge was tuned with, which puts each format's share within about two points.
 */
@Slow
class HomeAdvantageCalibrationTest {

    private static final int STRENGTH = 55;
    private static final PlayerRole[] ROLES = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.WICKETKEEPER, PlayerRole.ALL_ROUNDER, PlayerRole.PACE_BOWLER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.SPINNER, PlayerRole.SPINNER};

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
    private final PlayerGenerator generator = new PlayerGenerator(CricketAthletes.INSTANCE);

    @Test
    void homeSidesWinTheirShareOfDecidedMatchesInEveryFormat() {
        int each = Integer.getInteger("calibration.home", 60);
        for (CompetitionFormat format : CricketFormats.ALL) {
            // The short formats are quick to play, so they get a bigger sample than the four-day match
            int fixtures = CricketFormats.FOUR_DAY.equals(format) ? each : each * 3;
            double[] decided = play(format, fixtures);
            double share = decided[0] / (decided[0] + decided[1]);
            System.out.printf("HOME ADVANTAGE %-8s home wins %.3f of %d decided (of %d played)%n", format, share,
                    (int) (decided[0] + decided[1]), fixtures);
            assertEquals(MatchMinds.HOME_SHARE, share, CricketFormats.FOUR_DAY.equals(format) ? 0.2 : 0.12, format.name());
        }
    }

    /** @return the home wins and the away wins */
    private double[] play(CompetitionFormat format, int fixtures) {
        Random random = new Random(31L * format.rank() + 5);
        List<FixtureSetup> setups = new ArrayList<>();
        long id = 1;
        // Each pair plays twice, once at each side's ground, with fresh sides every few fixtures
        for (int pair = 0; setups.size() < fixtures; pair++) {
            Set<String> taken = new HashSet<>();
            FixtureSide first = side(1, random, taken);
            FixtureSide second = side(2, random, taken);
            for (int leg = 0; leg < 4 && setups.size() < fixtures; leg++) {
                FixtureSide home = leg % 2 == 0 ? first : second;
                FixtureSide away = leg % 2 == 0 ? second : first;
                Fixture fixture = new Fixture(id, 2000, 1, format, CountyPyramid.ONE, 0, home.clubId(), away.clubId(),
                        false);
                MatchGround ground = new MatchGround(home.name() + "'s ground", Boundary.REFERENCE,
                        OptionalLong.of(home.clubId()));
                setups.add(FixtureSetup.of(fixture, home, away, PitchType.BALANCED, FixtureSimulator.seedFor(11, id++))
                        .withGround(ground));
            }
        }
        double[] decided = new double[2];
        Map<Long, Fixture> fixtureOf = new HashMap<>();
        setups.forEach(setup -> fixtureOf.put(setup.fixture().id(), setup.fixture()));
        for (PlayedFixture played : simulator.playAll(setups)) {
            Outcome outcome = Outcome.of(fixtureOf.get(played.result().fixtureId()), played.result());
            if (outcome == Outcome.HOME_WIN) {
                decided[0]++;
            } else if (outcome == Outcome.AWAY_WIN) {
                decided[1]++;
            }
        }
        return decided;
    }

    private FixtureSide side(int clubId, Random random, Set<String> taken) {
        List<LeaguePlayer> xi = new ArrayList<>();
        for (PlayerRole role : ROLES) {
            xi.add(generator.generate(clubId * 100 + xi.size(),
                    new PlayerBrief(role, Nationality.ENGLISH, Region.NORTH, 27, STRENGTH), taken, random));
        }
        return new FixtureSide(clubId, "Club " + clubId, xi, null);
    }
}
