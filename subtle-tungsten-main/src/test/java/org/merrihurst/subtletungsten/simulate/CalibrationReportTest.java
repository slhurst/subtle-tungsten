package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CalibrationReportTest {

    @Autowired
    InningsSimulator inningsSimulator;

    private InningsSimulator.InningsSimulatorResultWrapper simulate(MatchType matchType) throws ExecutionException, InterruptedException {
        return inningsSimulator.massAnalysis(200, matchType, InningsSimulatorDeterminismTest.SOUTH_AFRICA,
                InningsSimulatorDeterminismTest.ENGLAND);
    }

    private static void assertBetween(double low, double high, InningsSimulator.InningsSimulatorResultWrapper result) {
        double average = Arrays.stream(result.runs()).average().orElseThrow();
        assertTrue(average >= low && average <= high, "average innings was " + average);
    }

    @Test
    void playerFiguresAddUpToTheTotals() throws ExecutionException, InterruptedException {
        CalibrationReport report = simulate(MatchType.TWENTY_OVER).report();

        assertEquals(report.runs(), report.batting().stream().mapToInt(CalibrationReport.Batting::runs).sum());
        assertEquals(report.runs(), report.bowling().stream().mapToInt(CalibrationReport.Bowling::runs).sum());
        assertEquals(report.balls(), report.batting().stream().mapToInt(CalibrationReport.Batting::balls).sum());
        assertEquals(report.wickets(), report.batting().stream().mapToInt(CalibrationReport.Batting::outs).sum());
        assertEquals("AN Cook", report.batting().getFirst().name());
        assertEquals(200, report.batting().getFirst().innings());
        assertEquals(100, List.of(WicketType.values()).stream().mapToDouble(report::dismissalShare).sum(), 0.001);
        assertTrue(report.format().contains("Runs per innings"));
    }

    /**
     * Loose bounds, so a change to the odds that re-pins the determinism test still can't drift far unnoticed. Only a
     * retune that means to move average innings outside them should widen them.
     */
    @Test
    void averageInningsStaysInLooseBounds() throws ExecutionException, InterruptedException {
        assertBetween(250, 380, simulate(MatchType.TEST));
        assertBetween(240, 360, simulate(MatchType.FIFTY_OVER));
        assertBetween(115, 180, simulate(MatchType.TWENTY_OVER));
    }

    @Test
    void figuresWithNothingToDivideByAreNotNumbers() {
        assertTrue(Double.isNaN(new CalibrationReport.Batting("A", 1, 3, 4, 0).average()));
        assertTrue(Double.isNaN(new CalibrationReport.Bowling("B", 6, 3, 0).average()));
        assertEquals(3, new CalibrationReport.Bowling("B", 6, 3, 0).economy());
    }

    @Test
    void measuresSayWhetherTheyAreOnTarget() {
        assertTrue(new CalibrationReport.Measure("m", 5, 1, 10).onTarget());
        assertFalse(new CalibrationReport.Measure("m", 0, 1, 10).onTarget());
        assertFalse(new CalibrationReport.Measure("m", 11, 1, 10).onTarget());
    }

    @Test
    void eachFormatHasItsOwnTargets() throws ExecutionException, InterruptedException {
        CalibrationReport.Measure runs = simulate(MatchType.FIFTY_OVER).report().measures().getFirst();

        assertEquals("Runs per innings", runs.name());
        assertEquals(270, runs.low());
        assertEquals(300, runs.high());
    }

    @Test
    void inningsDeclaredBeforeABallIsBowledCounts() {
        Innings innings = new Innings(InningsSimulatorDeterminismTest.SOUTH_AFRICA,
                InningsSimulatorDeterminismTest.ENGLAND, _ -> false, MatchType.TEST);
        innings.declare();

        CalibrationReport report = CalibrationReport.of(List.of(innings));

        assertEquals(1, report.innings());
        assertEquals(0, report.batting().getFirst().innings());
        assertTrue(report.format().contains("OFF"));
    }

    @Test
    void thereMustBeInningsToReportOn() {
        assertThrows(IllegalArgumentException.class, () -> CalibrationReport.of(List.of()));
    }
}
