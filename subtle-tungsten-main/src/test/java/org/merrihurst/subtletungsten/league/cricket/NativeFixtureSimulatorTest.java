package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The Rust port plays a fixture as {@link FixtureSimulator} does, in every field of every ball. Its library has to have
 * been built ({@code cargo build --release} in {@code subtle-tungsten-native}), and the tests that load it are skipped
 * where it hasn't.
 */
class NativeFixtureSimulatorTest {

    private static final Path LIBRARY = Path.of("..", "subtle-tungsten-native", "target", "release",
            System.mapLibraryName("subtle_tungsten_native"));

    private static NativeFixtureSimulator built() {
        assumeTrue(Files.isRegularFile(LIBRARY), "The native library hasn't been built");
        return new NativeFixtureSimulator(LIBRARY);
    }

    @Test
    void fixturesAreTheJavasInEveryFieldOfEveryBall() {
        assertAllAlike(built(), 0, 60);
    }

    /**
     * These have a normal draw from so far out in the tail that only a few in a hundred million come to it.
     */
    @Test
    void theRarestDrawsAreTheJavasToo() {
        for (int seed : new int[]{20208, 20226, 30397, 32731}) {
            assertAllAlike(built(), seed, seed + 1);
        }
    }

    @Test
    @Slow
    void hundredsMoreAreToo() {
        assertAllAlike(built(), 60, 600);
    }

    private static void assertAllAlike(NativeFixtureSimulator port, int from, int to) {
        FixtureSimulator java = new FixtureSimulator(new RainForecast());
        // Played side by side, as a career's are, which shows that none has anything of another's
        List<String> different = IntStream.range(from, to).parallel().mapToObj(seed -> {
            FixtureSetup setup = NativeFixtures.setup(seed);
            String difference = NativeFixtures.difference(java.simulate(setup), NativeFixtures.simulate(port, setup));
            return difference == null ? null : "Seed " + seed + ": " + difference;
        }).filter(Objects::nonNull).toList();
        assertTrue(different.isEmpty(), () -> different.size() + " differ, the first " + different.getFirst());
    }

    @Test
    void aFixtureItRefusesIsPlayedByTheJava() {
        NativeFixtureSimulator port = built();
        FixtureSetup setup = twoReservesOfOneName(NativeFixtures.setup(1));

        assertThrows(IllegalArgumentException.class, () -> port.start(setup));
        assertNull(NativeFixtures.difference(new FixtureSimulator(new RainForecast()).simulate(setup),
                new FixtureSimulator(new RainForecast(), Optional.of(port)).simulate(setup)));
    }

    private static FixtureSetup twoReservesOfOneName(FixtureSetup setup) {
        LeaguePlayer spare = NativeFixtures.setup(4).home().xi().getFirst();
        return new FixtureSetup(setup.fixture(), with(setup.home(), spare), with(setup.away(), spare),
                setup.pitchLeaning(), setup.seed(), setup.influences(), setup.tiredness(), setup.injuries(),
                setup.ground(), setup.groundkeeping());
    }

    private static FixtureSide with(FixtureSide side, LeaguePlayer reserve) {
        return new FixtureSide(side.clubId(), side.name(), side.xi(), side.wicketkeeperId(),
                Stream.concat(side.reserves().stream(), Stream.of(reserve)).toList(), side.captainId(),
                side.captaincy());
    }

    @Test
    void theSimulatorHasItPlayAndGivesTheSameResults() {
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast(), Optional.of(built()));
        List<FixtureSetup> setups = IntStream.range(1000, 1012).mapToObj(NativeFixtures::setup).toList();

        assertEquals(new FixtureSimulator(new RainForecast()).playAll(setups), simulator.playAll(setups));
    }

    @Test
    void aClosedFixtureIsNotPlayed() {
        NativeFixtureSimulator.Game game = built().start(NativeFixtures.setup(2));
        game.close();
        game.close();

        assertThrows(IllegalStateException.class, game::play);
    }

    @Test
    void aLibraryThatIsNotThereIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new NativeFixtureSimulator(Path.of("nowhere.so")));
    }
}
