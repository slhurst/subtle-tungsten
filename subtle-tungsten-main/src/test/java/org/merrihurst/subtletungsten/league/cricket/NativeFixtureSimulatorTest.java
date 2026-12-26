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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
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

    /** The enums as the port has them, for a change to one to be caught where the library hasn't been built too. */
    private static final String ENUMS = """
            PitchType BALANCED GREEN_SEAMER DUSTBOWL ROAD
            TimeOfYear UNKNOWN APRIL MAY JUNE JULY AUGUST SEPTEMBER
            Difficulty EASY NORMAL HARD
            Sky CLEAR CLOUDY OVERCAST
            Cause RAIN BAD_LIGHT
            End A B
            InningsStatus NEW IN_PROGRESS COMPLETE
            BattingAggression ATTACK NEUTRAL DEFEND
            Roller NONE LIGHT HEAVY
            Position FIRST_SLIP SECOND_SLIP THIRD_SLIP FOURTH_SLIP GULLY LEG_SLIP LEG_GULLY SHORT_LEG SILLY_POINT \
            SILLY_MID_OFF SILLY_MID_ON POINT COVER_POINT COVER EXTRA_COVER MID_OFF MID_ON MIDWICKET SQUARE_LEG \
            SHORT_FINE_LEG SHORT_THIRD_MAN LONG_LEG DEEP_THIRD_MAN DEEP_POINT DEEP_COVER LONG_OFF LONG_ON COW_CORNER \
            DEEP_MIDWICKET DEEP_SQUARE_LEG
            FieldPreset ATTACKING STANDARD DEFENSIVE SHORT_BALL_TRAP SPIN_ATTACKING SPIN_DEFENSIVE POWERPLAY DEATH \
            SAVE_THE_SINGLE
            WicketType BOWLED CAUGHT LBW RUN_OUT STUMPED RETIRED_OUT HIT_THE_BALL_TWICE HIT_WICKET \
            OBSTRUCTING_THE_FIELD TIMED_OUT
            Extra WIDE NO_BALL BYE LEG_BYE
            Appeal.Status PENDING NOT_REVIEWED UPHELD OVERTURNED
            Angle OVER_THE_WICKET ROUND_THE_WICKET WIDE_OVER_THE_WICKET WIDE_ROUND_THE_WICKET
            Bounce KEPT_LOW TRUE STEEP
            Variation.Kind STOCK GOOGLY TOP_SPINNER ARM_BALL SLOWER_BALL CUTTER
            ShotKind ORTHODOX RAMP REVERSE_SWEEP SWITCH_HIT
            Injury KNOCK SERIOUS CONCUSSION
            Fumble.Kind MISFIELD OVERTHROW
            RareCall SHORT_RUN HELMET_STRUCK FIELDER_ON_PITCH DELIBERATE_SHORT_RUN BATTER_ON_PITCH
            """;

    private static NativeFixtureSimulator built() {
        assumeTrue(Files.isRegularFile(LIBRARY), "The native library hasn't been built");
        return new NativeFixtureSimulator(LIBRARY);
    }

    @Test
    void everyEnumIsInThePortsOrder() {
        assertDoesNotThrow(() -> NativeFixtureSimulator.checkEnums(ENUMS));
        assertThrows(IllegalStateException.class,
                () -> NativeFixtureSimulator.checkEnums(ENUMS.replace("CLEAR CLOUDY", "CLOUDY CLEAR")));
        assertThrows(IllegalStateException.class, () -> NativeFixtureSimulator.checkEnums("End A B\n"));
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
