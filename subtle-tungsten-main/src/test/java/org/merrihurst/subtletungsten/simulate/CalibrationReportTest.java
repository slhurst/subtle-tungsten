package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

@Slow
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

        assertEquals(report.runs() - report.extras(),
                report.batting().stream().mapToInt(CalibrationReport.Batting::runs).sum());
        // Bowlers are charged wides and no-balls, but not byes and leg-byes
        int bowlerRuns = report.bowling().stream().mapToInt(CalibrationReport.Bowling::runs).sum();
        assertTrue(bowlerRuns < report.runs() && bowlerRuns > report.runs() - report.extras(), bowlerRuns + " runs");
        assertEquals(report.balls(), report.bowling().stream().mapToInt(CalibrationReport.Bowling::balls).sum());
        // Batters face legal balls and no-balls, and the bowlers bowl a few of those
        int faced = report.batting().stream().mapToInt(CalibrationReport.Batting::balls).sum();
        assertTrue(faced > report.balls() && faced < report.balls() * 1.02, faced + " balls faced");
        assertEquals(report.wickets(), report.batting().stream().mapToInt(CalibrationReport.Batting::outs).sum());
        // Every wide is a delivery that isn't a legal ball, and T20 umpires call a few in every hundred
        assertTrue(report.deliveries() >= report.balls() + report.wides(), report.deliveries() + " deliveries");
        assertTrue(report.widesPerHundred() > 1 && report.widesPerHundred() < 8, report.widesPerHundred() + " wides");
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
    void extrasAreAboutOneRunInTwenty() throws ExecutionException, InterruptedException {
        for (MatchType matchType : MatchType.values()) {
            CalibrationReport.Measure extras = simulate(matchType).report().measures().stream()
                    .filter(m -> m.name().equals("Extras %")).findFirst().orElseThrow();
            assertTrue(extras.value() > 3 && extras.value() < 8, matchType + ": " + extras.value());
        }
    }

    /**
     * The dismissal mix depends on the format and the ball, so each format's caught, bowled and LBW shares should land
     * in its own target range.
     */
    @Test
    void dismissalMixIsOnTargetInEveryFormat() throws ExecutionException, InterruptedException {
        List<String> mix = List.of("Caught %", "Bowled %", "LBW %");
        for (MatchType matchType : MatchType.values()) {
            simulate(matchType).report().measures().stream()
                    .filter(m -> mix.contains(m.name()))
                    .forEach(m -> assertTrue(m.onTarget(), matchType + ": " + m));
        }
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
    void aNonStrikerRunOutIsChargedToTheNonStriker() {
        Team england = InningsSimulatorDeterminismTest.ENGLAND;
        Player striker = england.players().get(0);
        Player nonStriker = england.players().get(1);
        Player newBatter = england.players().get(2);
        Player bowler = InningsSimulatorDeterminismTest.SOUTH_AFRICA.players().get(10);
        // The non-striker is run out first ball after a single, without facing, so the new batter takes strike
        ImmutableList.Builder<BallResult> balls = ImmutableList.builder();
        balls.add(BallResult.runOut(1, striker, true).withNonStriker(nonStriker));
        for (int i = 0; i < 5; i++) {
            balls.add(new BallResult(0, false, newBatter, null).withNonStriker(striker));
        }
        Innings innings = new Innings(InningsSimulatorDeterminismTest.SOUTH_AFRICA, england, _ -> false,
                MatchType.TWENTY_OVER);
        innings.addOver(new Over(bowler, balls.build(), striker, newBatter));

        CalibrationReport report = CalibrationReport.of(List.of(innings));

        assertEquals(new CalibrationReport.Batting(striker.name(), 1, 1, 1, 0), report.batting().get(0));
        assertEquals(new CalibrationReport.Batting(nonStriker.name(), 1, 0, 0, 1), report.batting().get(1));
        assertEquals(new CalibrationReport.Batting(newBatter.name(), 1, 0, 5, 0), report.batting().get(2));
        assertEquals(100, report.dismissalShare(WicketType.RUN_OUT));
    }

    @Test
    void neutralInningsHaveNoLandings() throws ExecutionException, InterruptedException {
        CalibrationReport report = simulate(MatchType.TWENTY_OVER).report();

        assertEquals(0, report.landings().balls());
        assertFalse(report.format().contains("Landed on target"));
    }

    @Test
    void detailedInningsReportWhereBallsLanded() throws ExecutionException, InterruptedException {
        CalibrationReport report = inningsSimulator.detailedAnalysis(200, MatchType.FIFTY_OVER,
                InningsSimulatorDeterminismTest.SOUTH_AFRICA, InningsSimulatorDeterminismTest.ENGLAND).report();
        CalibrationReport.Landings landings = report.landings();

        assertTrue(landings.balls() > report.balls(), "wides and no-balls land too");
        assertEquals(landings.balls(),
                landings.byLength().values().stream().mapToInt(CalibrationReport.Outcomes::balls).sum());
        assertEquals(report.wickets(),
                landings.byLength().values().stream().mapToInt(CalibrationReport.Outcomes::wickets).sum());
        assertTrue(landings.onTargetShare() > 50 && landings.onTargetShare() < 80, landings.onTargetShare() + "%");
        // Drawn pitches have every kind of feature between them, and the bowlers leave rough
        assertEquals(EnumSet.allOf(CalibrationReport.Ground.class), landings.byGround().keySet());
        assertTrue(report.format().contains("Landed on target"));
        assertTrue(report.format().contains("LOW_PATCH"));
    }

    /**
     * Landings are tuned to balance out, so on a balanced pitch with no features the detailed mode should score and
     * take wickets about as the neutral one does. It takes a thousand innings of each, as wides are rare enough in a
     * Test that two hundred leave their ratio a long way from its true value either way.
     */
    @Test
    void landingsAboutBalanceOutOnABalancedPitch() throws ExecutionException, InterruptedException {
        for (MatchType matchType : MatchType.values()) {
            CalibrationReport neutral = inningsSimulator.massAnalysis(1000, matchType,
                    InningsSimulatorDeterminismTest.SOUTH_AFRICA, InningsSimulatorDeterminismTest.ENGLAND).report();
            CalibrationReport detailed = inningsSimulator.detailedAnalysis(1000, matchType,
                    InningsSimulatorDeterminismTest.SOUTH_AFRICA, InningsSimulatorDeterminismTest.ENGLAND,
                    PitchSurface.NEUTRAL).report();

            assertEquals(1, (double) detailed.runs() / neutral.runs(), 0.05, matchType + " runs");
            assertEquals(1, (double) detailed.wickets() / neutral.wickets(), 0.1, matchType + " wickets");
            assertEquals(1, (double) detailed.extras() / neutral.extras(), 0.15, matchType + " extras");
            // Wides called from the landing are tuned to come about as often as drawn ones, so a change to how balls
            // land that moves them far shows here before the extras do
            assertEquals(1, detailed.widesPerHundred() / neutral.widesPerHundred(), 0.3, matchType + " wides");
        }
    }

    @Test
    void neutralInningsAreAllAtTheReferenceGround() throws ExecutionException, InterruptedException {
        CalibrationReport report = simulate(MatchType.TWENTY_OVER).report();

        assertEquals(Set.of(CalibrationReport.BoundaryBand.MIDDLE), report.byBoundary().keySet());
        assertEquals(200, report.byBoundary().get(CalibrationReport.BoundaryBand.MIDDLE).innings());
        assertEquals(0, report.byBoundary().get(CalibrationReport.BoundaryBand.MIDDLE).deepCatches(),
                "with no field set, nobody is known to be in the deep");
        assertFalse(report.format().contains("Deep ct"));
    }

    @Test
    void detailedInningsReportEachSizeOfGround() throws ExecutionException, InterruptedException {
        CalibrationReport report = inningsSimulator.detailedAnalysis(300, MatchType.TWENTY_OVER,
                InningsSimulatorDeterminismTest.SOUTH_AFRICA, InningsSimulatorDeterminismTest.ENGLAND).report();
        Map<CalibrationReport.BoundaryBand, CalibrationReport.AtGrounds> bands = report.byBoundary();

        assertEquals(EnumSet.allOf(CalibrationReport.BoundaryBand.class), bands.keySet());
        assertEquals(300, bands.values().stream().mapToInt(CalibrationReport.AtGrounds::innings).sum());
        assertEquals(report.runs(), bands.values().stream().mapToInt(CalibrationReport.AtGrounds::runs).sum());
        assertEquals(report.wickets(), bands.values().stream().mapToInt(CalibrationReport.AtGrounds::wickets).sum());
        CalibrationReport.AtGrounds shortGrounds = bands.get(CalibrationReport.BoundaryBand.SHORT);
        CalibrationReport.AtGrounds longGrounds = bands.get(CalibrationReport.BoundaryBand.LONG);
        assertTrue(shortGrounds.sixesPerInnings() > longGrounds.sixesPerInnings());
        assertTrue(shortGrounds.deepCatchesPerInnings() < longGrounds.deepCatchesPerInnings());
        assertTrue(shortGrounds.foursPerInnings() > 0 && shortGrounds.runsPerWicket() > 0);
        assertTrue(report.format().contains("Deep ct"));
    }

    @Test
    void groundsAreBandedByTheirRope() {
        assertEquals(CalibrationReport.BoundaryBand.SHORT, CalibrationReport.BoundaryBand.of(Boundary.round(64.9)));
        assertEquals(CalibrationReport.BoundaryBand.MIDDLE, CalibrationReport.BoundaryBand.of(Boundary.round(65)));
        assertEquals(CalibrationReport.BoundaryBand.MIDDLE, CalibrationReport.BoundaryBand.of(Boundary.REFERENCE));
        assertEquals(CalibrationReport.BoundaryBand.MIDDLE, CalibrationReport.BoundaryBand.of(Boundary.round(71)));
        assertEquals(CalibrationReport.BoundaryBand.LONG, CalibrationReport.BoundaryBand.of(Boundary.round(71.5)));
    }

    @Test
    void neutralInningsAreBowledToNoSetFields() throws ExecutionException, InterruptedException {
        CalibrationReport report = simulate(MatchType.TWENTY_OVER).report();

        assertTrue(report.fields().isEmpty());
        assertFalse(report.format().contains("4s/6s%"));
    }

    @Test
    void detailedInningsReportWhatCameOfEachField() throws ExecutionException, InterruptedException {
        CalibrationReport report = inningsSimulator.detailedAnalysis(200, MatchType.TWENTY_OVER,
                InningsSimulatorDeterminismTest.SOUTH_AFRICA, InningsSimulatorDeterminismTest.ENGLAND).report();
        Collection<CalibrationReport.Bowled> fields = report.fields().values();

        assertTrue(report.fields().containsKey(FieldPreset.DEATH));
        assertEquals(report.balls(), fields.stream().mapToInt(CalibrationReport.Bowled::balls).sum());
        assertEquals(report.bowling().stream().mapToInt(CalibrationReport.Bowling::runs).sum(),
                fields.stream().mapToInt(CalibrationReport.Bowled::runs).sum());
        assertEquals(report.bowling().stream().mapToInt(CalibrationReport.Bowling::wickets).sum(),
                fields.stream().mapToInt(CalibrationReport.Bowled::wickets).sum());
        assertTrue(report.format().contains("4s/6s%"));
    }

    @Test
    void aRunOutIsNoWicketForTheField() {
        Team england = InningsSimulatorDeterminismTest.ENGLAND;
        Player striker = england.players().get(0);
        Innings innings = new Innings(InningsSimulatorDeterminismTest.SOUTH_AFRICA, england, _ -> false,
                MatchType.TWENTY_OVER);
        innings.setField(new FieldSetting(
                FieldPreset.STANDARD.field(InningsPhase.POWERPLAY, BowlingStyle.FAST), FieldPreset.STANDARD));
        innings.addOver(new Over(InningsSimulatorDeterminismTest.SOUTH_AFRICA.players().get(10),
                ImmutableList.of(BallResult.runOut(1, striker, true).withNonStriker(england.players().get(1))),
                striker, england.players().get(2)));

        CalibrationReport.Bowled bowled = CalibrationReport.of(List.of(innings)).fields().get(FieldPreset.STANDARD);

        assertEquals(new CalibrationReport.Bowled(1, 1, 0, 0), bowled);
        assertTrue(Double.isNaN(bowled.ballsPerWicket()));
    }

    @Test
    void aFieldsFiguresArePerBallBowledToIt() {
        CalibrationReport.Bowled bowled = new CalibrationReport.Bowled(60, 50, 6, 2);

        assertEquals(5, bowled.economy());
        assertEquals(30, bowled.ballsPerWicket());
        assertEquals(10, bowled.boundaryShare());
    }

    @Test
    void thereMustBeInningsToReportOn() {
        assertThrows(IllegalArgumentException.class, () -> CalibrationReport.of(List.of()));
    }
}
