package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.TeamRepository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;

/**
 * The innings the Rust port plays, written into scorebooks here, are the ones this engine plays. The port's program
 * has to have been built ({@code cargo build --release} in {@code subtle-tungsten-native}), and the tests that run it
 * are skipped where it hasn't.
 */
class NativeEngineTest {

    private static final Path PROGRAM = Path.of("..", "subtle-tungsten-native", "target", "release", "innings-sim");
    private static final int INNINGS = 40;

    private static NativeEngine built() {
        assumeTrue(Files.isExecutable(PROGRAM), "The native engine hasn't been built");
        return new NativeEngine(PROGRAM);
    }

    @Test
    void everyBallOfEveryFormatIsTheOneThisEnginePlays() {
        NativeEngine engine = built();
        NativeEngineHarness.Sides sides = NativeEngineHarness.sides().get("rated");
        for (MatchType type : MatchType.values()) {
            assertPlaysAlike(engine, sides, type, Category.MEN);
        }
    }

    @Test
    void womensInningsAreTheOnesThisEnginePlays() {
        NativeEngine engine = built();
        NativeEngineHarness.Sides sides = NativeEngineHarness.sides().get("mixed").in(Category.WOMEN);
        assertPlaysAlike(engine, sides, MatchType.TEST, Category.WOMEN);
        assertPlaysAlike(engine, sides, MatchType.TWENTY_OVER, Category.WOMEN);
    }

    @Test
    void sidesWithOnlyTwoRatingsPlayAlikeToo() {
        NativeEngine engine = built();
        NativeEngineHarness.Sides sides = NativeEngineHarness.sides().get("flat");
        assertPlaysAlike(engine, sides, MatchType.TEST, Category.MEN);
        assertPlaysAlike(engine, sides, MatchType.FIFTY_OVER, Category.MEN);
    }

    private static void assertPlaysAlike(NativeEngine engine, NativeEngineHarness.Sides sides, MatchType type,
                                         Category category) {
        List<Innings> played = engine.innings(INNINGS, type, sides.bowling(), sides.batting(), category);
        assertEquals(INNINGS, played.size());
        for (int seed = 1; seed <= INNINGS; seed++) {
            Innings ours = InningsSimulator.neutralInnings(sides.bowling(), sides.batting(), seed, type, category);
            Innings theirs = played.get(seed - 1);
            String which = type.name() + " seed " + seed;
            // An over is a record of records, so this is every ball: who faced and bowled it, what came of it, who
            // caught it or dropped it, and what the umpire and a review made of it
            assertEquals(ours.getOvers(), theirs.getOvers(), which);
            assertEquals(ours.getRuns(), theirs.getRuns(), which);
            assertEquals(ours.getWickets(), theirs.getWickets(), which);
            assertEquals(ours.getStatus(), theirs.getStatus(), which);
            assertEquals(ours.isDeclared(), theirs.isDeclared(), which);
            assertEquals(form(ours.getBattingTeam()), form(theirs.getBattingTeam()), which);
            assertEquals(form(ours.getBowlingTeam()), form(theirs.getBowlingTeam()), which);
        }
    }

    private static List<Integer> form(Team team) {
        return team.players().stream().map(player -> player.form()).toList();
    }

    @Test
    void theSimulatorReportsTheSameWithTheNativeEngineAsWithout() throws ExecutionException, InterruptedException {
        assumeTrue(Files.isExecutable(PROGRAM), "The native engine hasn't been built");
        TeamRepository teams = mock(TeamRepository.class);
        InningsSimulator java = new InningsSimulator(teams);
        InningsSimulator rust = new InningsSimulator(teams, PROGRAM.toString());
        Team bowling = InningsSimulatorDeterminismTest.SOUTH_AFRICA;
        Team batting = InningsSimulatorDeterminismTest.ENGLAND;

        InningsSimulator.InningsSimulatorResultWrapper ours = java.massAnalysis(100, MatchType.TEST, bowling, batting);
        InningsSimulator.InningsSimulatorResultWrapper theirs =
                rust.massAnalysis(100, MatchType.TEST, bowling, batting);

        assertArrayEquals(ours.runs(), theirs.runs());
        assertArrayEquals(ours.overs(), theirs.overs());
        assertEquals(ours.seedForMax(), theirs.seedForMax());
        assertEquals(ours.seedForMin(), theirs.seedForMin());
        assertEquals(ours.report().format(), theirs.report().format());
    }

    @Test
    void onlyAFullSideThatNobodyCaptainsIsThePortsToPlay() {
        Team side = InningsSimulatorDeterminismTest.ENGLAND;

        assertTrue(NativeEngine.plays(side));
        assertFalse(NativeEngine.plays(side.captainedBy(side.players().getFirst())));
        assertFalse(NativeEngine.plays(new Team(side.players().subList(0, 10), side.name(), side.id())));
    }

    @Test
    void inningsInTheWindAreStillThisEngines() throws ExecutionException, InterruptedException {
        assumeTrue(Files.isExecutable(PROGRAM), "The native engine hasn't been built");
        TeamRepository teams = mock(TeamRepository.class);
        Team bowling = InningsSimulatorDeterminismTest.SOUTH_AFRICA;
        Team batting = InningsSimulatorDeterminismTest.ENGLAND;

        assertArrayEquals(new InningsSimulator(teams).inTheWind()
                        .massAnalysis(20, MatchType.TWENTY_OVER, bowling, batting).runs(),
                new InningsSimulator(teams, PROGRAM.toString()).inTheWind()
                        .massAnalysis(20, MatchType.TWENTY_OVER, bowling, batting).runs());
    }

    @Test
    void aBlankPathLeavesTheInningsToThisEngine() throws ExecutionException, InterruptedException {
        InningsSimulator simulator = new InningsSimulator(mock(TeamRepository.class), " ");

        assertEquals(1, simulator.massAnalysis(1, MatchType.TWENTY_OVER,
                InningsSimulatorDeterminismTest.SOUTH_AFRICA, InningsSimulatorDeterminismTest.ENGLAND).runs().length);
    }

    @Test
    void aProgramThatFailsIsNotBelieved(@TempDir Path directory) throws IOException {
        Path program = Files.writeString(directory.resolve("innings-sim"), "#!/bin/sh\nexit 3\n");
        assumeTrue(program.toFile().setExecutable(true) && Files.isExecutable(Path.of("/bin/sh")),
                "There are no shell scripts here");
        NativeEngine engine = new NativeEngine(program);

        // It's asked for no innings, so its status is the only thing wrong with what it printed
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> engine.innings(0, MatchType.TWENTY_OVER, InningsSimulatorDeterminismTest.SOUTH_AFRICA,
                        InningsSimulatorDeterminismTest.ENGLAND, Category.MEN));

        assertTrue(failure.getMessage().contains("exit status 3"), failure.getMessage());
    }

    @Test
    void aPathThatIsNotAProgramIsRefusedAtOnce() {
        assertThrows(IllegalArgumentException.class,
                () -> new InningsSimulator(mock(TeamRepository.class), "no/such/innings-sim"));
    }
}
