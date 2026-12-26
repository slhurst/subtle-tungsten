package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.NativeFixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.PlayerRole;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Times {@link FixtureSimulator} on fixed fixtures, to tell whether a change makes simulating a match faster. Run it
 * with {@code [matches [rounds [formats]]]}, where the formats are {@link CompetitionFormat}s separated by commas; it
 * defaults to every format.
 * <p>
 * Each format's fixtures are the same from run to run and are played on one thread, a round after a round, with the
 * first rounds thrown away while the JIT warms up. The checksum is of every ball's runs and wicket and every result,
 * so a change that is only meant to be faster must leave it alone.
 * <p>
 * With the system property {@code subtletungsten.native-library} set to the path of the Rust port's library, it's the
 * port that plays, whose checksums must be the same.
 */
public final class FixtureBenchmark {

    private static final int DEFAULT_MATCHES = 40;
    private static final int DEFAULT_ROUNDS = 7;
    private static final int WARM_UP_ROUNDS = 3;
    private static final int HOME = 1;
    private static final int AWAY = 2;
    private static final PlayerRole[] ORDER = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.ALL_ROUNDER, PlayerRole.WICKETKEEPER, PlayerRole.SPINNER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER};

    private FixtureBenchmark() {
    }

    public static void main(String[] args) {
        int matches = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_MATCHES;
        int rounds = args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_ROUNDS;
        if (matches < 1 || rounds < 1) {
            throw new IllegalArgumentException("There must be at least one match and one round");
        }
        List<CompetitionFormat> formats = args.length > 2
                ? Arrays.stream(args[2].split(",")).map(CricketFormats::named).toList()
                : CricketFormats.ALL;
        String library = System.getProperty("subtletungsten.native-library");
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast(),
                Optional.ofNullable(library).map(NativeFixtureSimulator::new));
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        SplittableRandom random = new SplittableRandom(42);
        Set<String> taken = new HashSet<>();
        FixtureSide home = side(HOME, "Home", players, taken, random);
        FixtureSide away = side(AWAY, "Away", players, taken, random);
        System.out.printf("%-9s %8s %10s %12s %12s  %s%n", "format", "matches", "ms/match", "balls/match",
                "ns/ball", "checksum");
        for (CompetitionFormat format : formats) {
            List<FixtureSetup> setups = new ArrayList<>();
            for (int i = 0; i < matches; i++) {
                Fixture fixture = new Fixture(i + 1, 2000, 1, format, CountyPyramid.ONE, 0, HOME, AWAY, false);
                setups.add(FixtureSetup.of(fixture, home, away, PitchType.values()[i % PitchType.values().length],
                        FixtureSimulator.seedFor(42, i + 1)));
            }
            for (int round = 0; round < WARM_UP_ROUNDS; round++) {
                play(simulator, setups);
            }
            Round best = play(simulator, setups);
            for (int round = 1; round < rounds; round++) {
                Round played = play(simulator, setups);
                if (played.nanos < best.nanos) {
                    best = played;
                }
            }
            System.out.printf(Locale.ROOT, "%-9s %8d %10.2f %12.0f %12.0f  %08x%n", format, matches,
                    best.nanos / 1e6 / matches, (double) best.balls / matches, (double) best.nanos / best.balls,
                    best.checksum);
        }
    }

    /**
     * A round's time is its fastest, as anything else the machine is doing only ever makes one slower.
     */
    private record Round(long nanos, long balls, int checksum) {
    }

    private static Round play(FixtureSimulator simulator, List<FixtureSetup> setups) {
        long balls = 0;
        int checksum = 0;
        long start = System.nanoTime();
        for (FixtureSetup setup : setups) {
            FixtureSimulator.Simulation simulation = simulator.simulate(setup);
            for (Innings innings : simulation.match().inningses()) {
                for (Over over : innings.getOvers()) {
                    for (BallResult ball : over.ballResults()) {
                        balls++;
                        checksum = 31 * (31 * checksum + ball.runs()) + (ball.wicket() ? 1 : 0);
                    }
                }
            }
            checksum = 31 * checksum + simulation.played().result().summary().hashCode();
        }
        return new Round(System.nanoTime() - start, balls, checksum);
    }

    private static FixtureSide side(int clubId, String name, PlayerGenerator players, Set<String> taken,
                                    SplittableRandom random) {
        List<LeaguePlayer> xi = new ArrayList<>();
        for (int i = 0; i < ORDER.length; i++) {
            xi.add(players.generate(clubId * 100 + i,
                    new PlayerBrief(ORDER[i], Nationality.ENGLISH, Region.SOUTH, 28, 70), taken, random));
        }
        return new FixtureSide(clubId, name, xi, null);
    }
}
