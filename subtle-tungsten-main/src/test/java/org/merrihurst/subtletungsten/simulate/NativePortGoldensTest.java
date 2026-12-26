package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.NativeFieldChooserHarness;
import org.merrihurst.subtletungsten.engine.NativeFieldHarness;
import org.merrihurst.subtletungsten.engine.NativeFieldingHarness;
import org.merrihurst.subtletungsten.engine.NativeOverHarness;
import org.merrihurst.subtletungsten.engine.NativePitchAndBowlingHarness;
import org.merrihurst.subtletungsten.engine.NativeStrokesHarness;
import org.merrihurst.subtletungsten.engine.ball.NativeDeliveryHarness;
import org.merrihurst.subtletungsten.engine.mind.NativeCaptainHarness;
import org.merrihurst.subtletungsten.league.cricket.NativeFixtures;
import org.merrihurst.subtletungsten.league.cricket.NativeScorebookHarness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.DoubleUnaryOperator;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.abort;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The Rust port of the whole match engine ({@code subtle-tungsten-native/src/full}) checks itself against what
 * harnesses here wrote of this engine, and nothing builds it in CI. So this has each harness write its goldens again,
 * and fails when they aren't the ones the port was checked against. {@link NativeEngineGoldensTest} does the same for
 * the port of the neutral innings.
 */
class NativePortGoldensTest {

    private static final Path GOLDENS = Path.of("..", "subtle-tungsten-native", "tests", "golden", "full");
    private static final Path LIBRARY = Path.of("..", "subtle-tungsten-native", "target", "release",
            System.mapLibraryName("subtle_tungsten_native"));

    /** Those that take well under two seconds. A new harness is a line here, or in {@link #SLOW} if it takes longer. */
    static final List<Harness> QUICK = List.of(
            new Harness(NativeFieldHarness.class, NativeFieldHarness::main, "fields_"),
            new Harness(NativeFieldChooserHarness.class, NativeFieldChooserHarness::main, "field_chooser"),
            new Harness(NativeFieldingHarness.class, NativeFieldingHarness::main, "fielding_"),
            new Harness(NativeDeliveryHarness.class, NativeDeliveryHarness::main, "delivery_"),
            new Harness(NativePitchAndBowlingHarness.class, NativePitchAndBowlingHarness::main, "climate_",
                    "surface_prepared", "surface_in_play", "bowling_"),
            new Harness(NativeStrokesHarness.class, NativeStrokesHarness::main, "strokes_", "surface_wear"));

    static final List<Harness> SLOW = List.of(
            new Harness(NativeOverHarness.class, NativeOverHarness::main, "overs"),
            new Harness(NativeCaptainHarness.class, NativeCaptainHarness::main, "captain_"),
            new Harness(NativeScorebookHarness.class, NativeScorebookHarness::main, "scorebook_"),
            // Whole fixtures, which are what notice a change to how the engine's parts are put together
            new Harness(NativeFixtures.class, args -> NativeFixtures.withoutSetups(Path.of(args[0])), "fixtures_"));

    /**
     * What {@link #maths()} gave where the goldens were written. Java lets {@code Math}'s functions differ in the last
     * place between processors and versions, and the goldens hold doubles to the last bit, many of them hashed, so
     * there's no comparing them within a tolerance. JDK 25 and 27 on x86-64 round alike.
     */
    private static final String MATHS = "892587ff87f6ee5b";

    /** A harness, and what the names of the goldens it writes start with, which are nobody else's. */
    record Harness(Class<?> type, Main main, List<String> goldens) {

        Harness(Class<?> type, Main main, String... goldens) {
            this(type, main, List.of(goldens));
        }

        boolean writes(String file) {
            return goldens.stream().anyMatch(file::startsWith);
        }

        @Override
        public String toString() {
            return type.getSimpleName();
        }
    }

    @FunctionalInterface
    interface Main {
        void run(String[] args) throws IOException;
    }

    @ParameterizedTest
    @FieldSource("QUICK")
    void goldensAreAsTheEngineWritesThem(Harness harness, @TempDir Path written) throws IOException {
        assertWritesTheGoldens(harness, written);
    }

    @Slow
    @ParameterizedTest
    @FieldSource("SLOW")
    void goldensOfWholeOversAndMatchesAreAsTheEngineWritesThem(Harness harness, @TempDir Path written)
            throws IOException {
        assertWritesTheGoldens(harness, written);
    }

    /**
     * What the port is given of a fixture is written only by the code that gives it, which takes the library. The other
     * tests leave those lines out and check the matches made of them.
     */
    @Slow
    @Test
    void fixturesCrossToThePortAsWritten(@TempDir Path written) throws IOException {
        assumeTrue(Files.isRegularFile(LIBRARY), "The native library hasn't been built");
        NativeFixtures.withSetups(written, LIBRARY);
        Harness fixtures = SLOW.stream().filter(harness -> harness.type() == NativeFixtures.class).findFirst()
                .orElseThrow();
        assertGoldens(fixtures, written, NativeFixtures::withHistoryInOrder);
    }

    @Test
    void everyGoldenHasOneHarness() throws IOException {
        for (String file : files(GOLDENS)) {
            assertEquals(1, Stream.concat(QUICK.stream(), SLOW.stream()).filter(h -> h.writes(file)).count(),
                    "The harness that writes " + file + " must be listed in this test, once");
        }
    }

    private static void assertWritesTheGoldens(Harness harness, Path directory) throws IOException {
        harness.main().run(new String[]{directory.toString()});
        assertGoldens(harness, directory, harness.type() == NativeFixtures.class
                ? line -> line.startsWith(NativeFixtures.SETUP) ? NativeFixtures.SETUP : line : line -> line);
    }

    /**
     * @param compared what of a line, committed or written, is compared
     */
    private static void assertGoldens(Harness harness, Path directory, UnaryOperator<String> compared)
            throws IOException {
        Set<String> committed = files(GOLDENS).stream().filter(harness::writes)
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(committed, files(directory), harness + " doesn't write the files that are committed. "
                + remedy(harness));
        for (String file : committed) {
            String difference = firstDifference(
                    Files.readAllLines(GOLDENS.resolve(file)).stream().map(compared).toList(),
                    Files.readAllLines(directory.resolve(file)).stream().map(compared).toList());
            if (difference != null) {
                differs(file + " differs " + difference, harness);
            }
        }
    }

    /**
     * Only a file that differs asks about the maths, so wherever the rounding makes no difference, everything is
     * checked in full. In CI it's a failure all the same, as nobody would notice that the check had stopped being made.
     */
    private static void differs(String difference, Harness harness) {
        if (maths().equals(MATHS)) {
            fail(difference + "\n" + remedy(harness));
        }
        String reason = difference + "\nMath's functions round differently here than where the goldens were written, so"
                + " this may be no change to the engine.";
        if (System.getenv("CI") != null) {
            fail(reason + " Unless it is one, write the goldens again on CI's JDK and update MATHS in this test to "
                    + maths() + ".");
        }
        abort(reason);
    }

    private static String remedy(Harness harness) {
        return "If the engine was meant to change, write the goldens again by running " + harness.type().getName()
                + " (in the main module's tests) with "
                + (harness.type() == NativeFixtures.class ? "the port's library, golden and " : "")
                + "the directory subtle-tungsten-native/tests/golden/full, then"
                + " change the crate to match until its tests pass (cargo test --release).";
    }

    private static String firstDifference(List<String> committed, List<String> written) {
        for (int i = 0; i < Math.max(committed.size(), written.size()); i++) {
            String before = i < committed.size() ? committed.get(i) : null;
            String now = i < written.size() ? written.get(i) : null;
            if (before == null || !before.equals(now)) {
                return "first at line " + (i + 1) + ":\n  committed: " + shown(before) + "\n  now:       " + shown(now);
            }
        }
        return null;
    }

    private static String shown(String line) {
        if (line == null) {
            return "(no such line)";
        }
        return line.length() <= 200 ? line : line.substring(0, 200) + "…";
    }

    private static Set<String> files(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(file -> file.getFileName().toString()).collect(Collectors.toCollection(TreeSet::new));
        }
    }

    /**
     * A hash of the functions the engine's odds and draws use, over what it asks of them: a wind's bearings in half
     * degrees, a normal curve's tail, and the powers of a bowler's speed.
     */
    private static String maths() {
        long hash = hash(1, 3600, i -> Math.cos(Math.toRadians(i / 2)));
        hash = hash(hash, 4000, i -> Math.exp(-(i / 1000) * (i / 1000)));
        hash = hash(hash, 120, i -> Math.pow(i / 80, 4));
        return Long.toHexString(hash);
    }

    private static long hash(long hash, int upTo, DoubleUnaryOperator function) {
        for (int i = 0; i <= upTo; i++) {
            hash = hash * 31 + Double.doubleToRawLongBits(function.applyAsDouble(i));
        }
        return hash;
    }
}
