package org.merrihurst.subtletungsten.league;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.league.world.PlayerBrief;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.world.PlayerRole;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Plays sides of the same strength against each other at a neutral ground in the limited-overs formats, with the
 * weather drawn as a career draws it, and prints how often the side that won the toss won a decided match, with dew
 * forecast and without. The computer always bowls first when dew is forecast ({@code TossChooser}), so if dew helped the
 * side chasing too much, the toss would settle those matches. Set {@code -Dcalibration.dew=2000} for the sample the
 * figures in the README's "Weather" come from.
 */
@Slow
class DewTossCalibrationTest {

    private static final int STRENGTH = 55;
    private static final PlayerRole[] ROLES = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.WICKETKEEPER, PlayerRole.ALL_ROUNDER, PlayerRole.PACE_BOWLER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.SPINNER, PlayerRole.SPINNER};

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
    private final PlayerGenerator generator = new PlayerGenerator(CricketAthletes.INSTANCE);

    @Test
    void theTossDoesNotSettleMatchesWithDew() {
        int fixtures = Integer.getInteger("calibration.dew", 300);
        for (CompetitionFormat format : List.of(CompetitionFormat.ONE_DAY, CompetitionFormat.T20)) {
            // Won by the toss winner, and decided, with dew and without
            int[] won = new int[2];
            int[] decided = new int[2];
            int[] chased = new int[2];
            for (Match match : play(format, fixtures)) {
                MatchResult result = match.result();
                if (result == null || result.winner() == null || result.drawn() || result.isTie()
                        || match.inningses().size() < 2) {
                    continue;
                }
                int dew = match.weather().dew() ? 1 : 0;
                decided[dew]++;
                won[dew] += result.winner().equals(match.toss().winner()) ? 1 : 0;
                chased[dew] += result.winner().equals(match.inningses().get(1).getBattingTeam()) ? 1 : 0;
            }
            for (int dew = 1; dew >= 0; dew--) {
                System.out.printf("DEW %-6s %-7s toss winner won %.3f, side chasing won %.3f, of %d decided%n",
                        format, dew == 1 ? "dew" : "no dew", won[dew] / (double) decided[dew],
                        chased[dew] / (double) decided[dew], decided[dew]);
            }
            assertEquals(0.5, won[1] / (double) decided[1], 0.15, format.name());
        }
    }

    private List<Match> play(CompetitionFormat format, int fixtures) {
        Random random = new Random(17L * format.ordinal() + 3);
        List<FixtureSetup> setups = new ArrayList<>();
        long id = 1;
        while (setups.size() < fixtures) {
            Set<String> taken = new HashSet<>();
            FixtureSide home = side(1, random, taken);
            FixtureSide away = side(2, random, taken);
            for (int leg = 0; leg < 4 && setups.size() < fixtures; leg++) {
                Fixture fixture = new Fixture(id, 2000, 1, format, Division.ONE, 0, home.clubId(), away.clubId(),
                        false);
                setups.add(FixtureSetup.of(fixture, home, away, PitchType.BALANCED,
                        FixtureSimulator.seedFor(23, id++)));
            }
        }
        return setups.parallelStream().map(setup -> simulator.simulate(setup).match()).toList();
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
