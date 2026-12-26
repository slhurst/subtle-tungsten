package org.merrihurst.subtletungsten.engine.chance;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.Match;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The Rust port's win chances are near the Java's. Its library has to have been built ({@code cargo build --release} in
 * {@code subtle-tungsten-native}), and the tests that load it are skipped where it hasn't.
 * {@link NativeWinChanceComparison} measures how near over many more matches.
 */
class NativeWinSimulatorTest {

    private static final Path LIBRARY = Path.of("..", "subtle-tungsten-native", "target", "release",
            System.mapLibraryName("subtle_tungsten_native"));
    private static final int RUNS = 200;
    /** Four times the usual gap between the two, the luck of the Java's few runs included. */
    private static final double FAR = 0.16;

    private static NativeWinSimulator built() {
        assumeTrue(Files.isRegularFile(LIBRARY), "The native library hasn't been built");
        return new NativeWinSimulator(LIBRARY);
    }

    @Test
    void chancesAreNearTheJavaEngines() {
        NativeWinSimulator port = built();
        for (CompetitionFormat format : new CompetitionFormat[]{CricketFormats.T20, CricketFormats.ONE_DAY}) {
            for (Match match : NativeWinChanceComparison.played(format, 4, 5)) {
                Match start = WinSimulator.at(match, 0, 0);
                assertTrue(NativeWinSimulator.plays(start));
                Chance java = WinSimulator.chance(match, 0, 0, RUNS);
                Chance rust = port.playOut(start, 5_000, 2, null).chance();
                assertEquals(java.win(), rust.win(), FAR, format.name() + " " + match.id());
                assertEquals(1, rust.win() + rust.draw() + rust.loss(), 1e-9);
            }
        }
    }

    @Test
    void aPositionThePortHasNoRulesForHasTheJavaEnginesChances() {
        NativeWinSimulator port = built();
        Match lit = NativeWinChanceComparison.played(CricketFormats.FOUR_DAY, 1, 6).getFirst().withDayNight(true);
        assertFalse(NativeWinSimulator.plays(WinSimulator.at(lit, 0, 0)));
        assertEquals(WinSimulator.chance(lit, 0, 0, 10), port.chance(lit, 0, 0, 10));
    }

    @Test
    void aFinishedMatchHasItsResult() {
        NativeWinSimulator port = built();
        Match match = NativeWinChanceComparison.played(CricketFormats.T20, 1, 6).getFirst();
        int last = match.inningses().size() - 1;
        int balls = match.getLatestInnings().getOvers().stream().mapToInt(over -> over.ballResults().size()).sum();
        assertEquals(WinSimulator.chance(match, last, balls, 1), port.chance(match, last, balls, 1));
    }

    @Test
    void theNumberOfThreadsDoesNotChangeTheAnswer() {
        NativeWinSimulator port = built();
        Match start = WinSimulator.at(NativeWinChanceComparison.played(CricketFormats.T20, 1, 6).getFirst(), 0, 30);
        assertEquals(port.playOut(start, 500, 1, null), port.playOut(start, 500, 3, null));
    }

    @Test
    void aMatchNotYetStartedIsNotPlayed() {
        Match played = NativeWinChanceComparison.played(CricketFormats.T20, 1, 6).getFirst();
        assertFalse(NativeWinSimulator.plays(new Match(1, ImmutableList.of(), played.playerTeam(), played.opposingTeam(),
                played.type())));
    }
}
