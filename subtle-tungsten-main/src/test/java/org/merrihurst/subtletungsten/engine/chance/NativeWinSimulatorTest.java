package org.merrihurst.subtletungsten.engine.chance;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.Reserves;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The Rust port's win chances are near the Java's, or the Java's own where its whole engine finds them. Its library has
 * to have been built ({@code cargo build --release} in {@code subtle-tungsten-native}), and the tests that load it are
 * skipped where it hasn't.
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
    void aPositionTheApproximationHasNoRulesForHasTheChancesTheJavaWouldFindWithMoreRuns() {
        NativeWinSimulator port = built();
        Match lit = NativeWinChanceComparison.played(CricketFormats.FOUR_DAY, 1, 6).getFirst().withDayNight(true);
        assertFalse(NativeWinSimulator.plays(WinSimulator.at(lit, 0, 0)));
        assertEquals(WinSimulator.chance(lit, 0, 0, 10 * NativeWinSimulator.EXACT_RUNS_FOR_EACH),
                port.chance(lit, 0, 0, 10));
    }

    /**
     * Every kind of match stopped anywhere, whatever it's waiting for. {@link NativePositions} compares as many as it's
     * asked to.
     */
    @Slow
    @Test
    void theWholeEnginePlaysEveryMatchOutAsTheJavaDoes() {
        NativeWinSimulator port = built();
        List<String> different = IntStream.range(0, 300).mapToObj(seed -> {
            Match from = NativePositions.place(seed).from();
            String difference = NativePositions.difference(port, from);
            return difference == null ? null : seed + " " + NativePositions.kinds(from) + ": " + difference;
        }).filter(Objects::nonNull).toList();
        assertEquals(List.of(), different);
    }

    @Test
    void theNumberOfThreadsDoesNotChangeTheWholeEnginesAnswer() {
        NativeWinSimulator port = built();
        Match from = NativePositions.place(2).from();
        assertEquals(port.playOutExactly(from, 25, 1), port.playOutExactly(from, 25, 4));
    }

    /** Needs no library, so that a position that can't be written is found where there isn't one too. */
    @Test
    void everyKindOfPositionCanBeWritten() {
        for (int seed = 0; seed < 40; seed++) {
            Match from = NativePositions.place(seed).from();
            assertTrue(NativePosition.crosses(from));
            NativePosition position = NativePosition.of(from);
            assertEquals(from.playerTeam().players().size() + from.opposingTeam().players().size()
                    + from.reserves().of(from.playerTeam()).size() + from.reserves().of(from.opposingTeam()).size(),
                    position.players()[0]);
            assertEquals(from.id(), position.row()[0]);
        }
    }

    @Test
    void twoPlayersOfOneNameAreLeftToTheJava() {
        Match match = NativePositions.place(1).from();
        Reserves twins = new Reserves(Map.of(match.playerTeam().id(), List.of(match.playerTeam().players().getFirst())));
        assertFalse(NativePosition.crosses(match.withReserves(twins)));
    }

    @Test
    void whatThePortCannotBeGivenHasTheJavaEnginesChances() {
        NativeWinSimulator port = built();
        Match lit = NativeWinChanceComparison.played(CricketFormats.FOUR_DAY, 1, 6).getFirst().withDayNight(true);
        Match twins = lit.withReserves(new Reserves(Map.of(lit.playerTeam().id(),
                List.of(lit.playerTeam().players().getFirst()))));
        assertEquals(WinSimulator.chance(twins, 0, 0, 10), port.chance(twins, 0, 0, 10));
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
