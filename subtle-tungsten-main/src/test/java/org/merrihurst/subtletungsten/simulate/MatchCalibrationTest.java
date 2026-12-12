package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

@Slow
@SpringBootTest
class MatchCalibrationTest {

    private static final Team SOUTH_AFRICA =
            InningsSimulatorDeterminismTest.SOUTH_AFRICA;
    private static final Team ENGLAND =
            InningsSimulatorDeterminismTest.ENGLAND;

    @Autowired
    InningsSimulator inningsSimulator;

    @Test
    void sidesTakeTurnsToBat() {
        List<Innings> match = InningsSimulator.playMatch(SOUTH_AFRICA, ENGLAND, 1, MatchType.TEST);

        assertTrue(match.size() >= 3, match.size() + " innings");
        for (int i = 0; i < match.size(); i++) {
            assertEquals(i % 2 == 0 ? ENGLAND : SOUTH_AFRICA, match.get(i).getBattingTeam());
            assertEquals(InningsStatus.COMPLETE, match.get(i).getStatus());
        }
    }

    @Test
    void aMatchIsTheSameEveryTimeForASeed() {
        List<Innings> once = InningsSimulator.playMatch(SOUTH_AFRICA, ENGLAND, 7, MatchType.FIFTY_OVER);
        List<Innings> again = InningsSimulator.playMatch(SOUTH_AFRICA, ENGLAND, 7, MatchType.FIFTY_OVER);

        assertEquals(once.stream().map(Innings::getRuns).toList(), again.stream().map(Innings::getRuns).toList());
    }

    @Test
    void theSideBattingLastStopsOnceItHasWon() {
        List<Innings> match = InningsSimulator.playMatch(SOUTH_AFRICA, ENGLAND, 3, MatchType.TWENTY_OVER);

        assertEquals(2, match.size());
        Innings chase = match.getLast();
        boolean bowledOut = chase.getWickets() == 10 || chase.getOvers().size() == 20;
        // Either the chase ran out of wickets or overs, or it got past the target and stopped there, in the over it did
        assertTrue(bowledOut || chase.getRuns() > match.getFirst().getRuns(), chase.getRuns() + " runs");
        assertTrue(bowledOut || chase.getRuns() <= match.getFirst().getRuns() + 6, chase.getRuns() + " runs");
    }

    @Test
    void battingGetsHarderAsATestGoesOn() throws ExecutionException, InterruptedException {
        MatchCalibration calibration = inningsSimulator.matchAnalysis(100, MatchType.TEST, SOUTH_AFRICA, ENGLAND);

        assertEquals(100, calibration.matches());
        assertEquals(4, calibration.byPlace().size());
        MatchCalibration.Place first = calibration.byPlace().getFirst();
        MatchCalibration.Place last = calibration.byPlace().getLast();
        assertEquals(100, first.innings());
        assertTrue(last.runsPerWicket() < first.runsPerWicket(),
                last.runsPerWicket() + " runs per wicket in the fourth innings");
        assertTrue(last.spinShare() > first.spinShare(), last.spinShare() + "% to spin in the fourth innings");
        // Three places are compared with the first, then there's the spinners' share over whole matches
        assertEquals(4, calibration.measures().size());
        String report = calibration.format();
        assertTrue(report.contains("Innings 4 runs/wkt vs 1st"), report);
    }

    @Test
    void placesCountEveryWicket() throws ExecutionException, InterruptedException {
        MatchCalibration calibration = inningsSimulator.matchAnalysis(20, MatchType.TWENTY_OVER, SOUTH_AFRICA,
                ENGLAND);

        assertEquals(2, calibration.byPlace().size());
        for (MatchCalibration.Place place : calibration.byPlace()) {
            assertEquals(100, List.of(WicketType.values()).stream().mapToDouble(place::dismissalShare).sum(), 0.001);
            assertTrue(place.wickets() <= place.allWickets());
            assertTrue(place.spinWickets() <= place.wickets());
            assertTrue(place.ballsPerWicket() > 0);
        }
        assertEquals(2, calibration.measures().size());
    }

    @Test
    void aFigureWithoutWicketsIsOffTarget() {
        MatchCalibration.Place first = new MatchCalibration.Place(1, 1, 30, 12, Map.of(), 0, 0);
        MatchCalibration.Place second = new MatchCalibration.Place(2, 1, 20, 12,
                Map.of(WicketType.BOWLED, 1), 1, 1);

        List<CalibrationReport.Measure> measures = new MatchCalibration(MatchType.TWENTY_OVER, 1,
                List.of(first, second)).measures();

        assertEquals(2, measures.size());
        assertFalse(measures.getFirst().onTarget());
    }

    @Test
    void aPlaceWithoutWicketsHasNoFigures() {
        MatchCalibration.Place place = new MatchCalibration.Place(1, 1, 30, 12, Map.of(), 0, 0);

        assertTrue(Double.isNaN(place.runsPerWicket()));
        assertTrue(Double.isNaN(place.spinShare()));
        String report = new MatchCalibration(MatchType.TWENTY_OVER, 1, List.of(place)).format();
        assertTrue(report.contains(" - "), report);
    }

    @Test
    void aSideCantPlayItself() {
        assertThrows(IllegalArgumentException.class,
                () -> InningsSimulator.playMatch(ENGLAND, ENGLAND, 1, MatchType.TWENTY_OVER));
    }

    @Test
    void thereMustBeMatchesToReportOn() {
        assertThrows(IllegalArgumentException.class, () -> MatchCalibration.of(MatchType.TEST, List.of()));
    }
}
