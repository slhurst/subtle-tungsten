package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The wind helps as much one way as it hinders the other, so over many matches, each with a wind of its own, everything
 * the reports measure must come out as it does in a calm.
 */
@Slow
@SpringBootTest
class WindCalibrationTest {

    private static final Team SOUTH_AFRICA = InningsSimulatorDeterminismTest.SOUTH_AFRICA;
    private static final Team ENGLAND = InningsSimulatorDeterminismTest.ENGLAND;

    @Autowired
    InningsSimulator inningsSimulator;

    @Test
    void windsAverageOutOverManyInnings() throws ExecutionException, InterruptedException {
        for (MatchType type : List.of(MatchType.TWENTY_OVER, MatchType.FIFTY_OVER, MatchType.TEST)) {
            int innings = type == MatchType.TWENTY_OVER ? 4000 : type == MatchType.FIFTY_OVER ? 2000 : 1000;
            CalibrationReport calm = inningsSimulator.detailedAnalysis(innings, type, SOUTH_AFRICA, ENGLAND).report();
            CalibrationReport windy = inningsSimulator.inTheWind()
                    .detailedAnalysis(innings, type, SOUTH_AFRICA, ENGLAND).report();
            compare(type + " innings", calm.measures(), windy.measures());
            double calmSixes = sixes(calm);
            double windySixes = sixes(windy);
            System.out.printf("WIND %s sixes per innings: calm %.3f, windy %.3f%n", type, calmSixes, windySixes);
            assertEquals(calmSixes, windySixes, 0.08 * calmSixes + 0.05, type + " sixes");
        }
    }

    @Test
    void windsAverageOutOverWholeTests() throws ExecutionException, InterruptedException {
        compare("Test match", inningsSimulator.matchAnalysis(300, MatchType.TEST, SOUTH_AFRICA, ENGLAND).measures(),
                inningsSimulator.inTheWind().matchAnalysis(300, MatchType.TEST, SOUTH_AFRICA, ENGLAND).measures());
    }

    private static double sixes(CalibrationReport report) {
        int innings = report.byBoundary().values().stream().mapToInt(CalibrationReport.AtGrounds::innings).sum();
        return (double) report.byBoundary().values().stream().mapToInt(CalibrationReport.AtGrounds::sixes).sum()
                / innings;
    }

    /**
     * A windy figure may differ from the calm one by chance, but may not leave a target the calm one is on by more than
     * a hair: a twentieth of the target's width. In 300 Tests chance moves an innings' figure by more than that, and the
     * second innings' lands just under its target; over 3,000 it's well inside (docs/wind.md).
     */
    private static void compare(String what, List<CalibrationReport.Measure> calm,
                                List<CalibrationReport.Measure> windy) {
        for (int i = 0; i < calm.size(); i++) {
            CalibrationReport.Measure before = calm.get(i);
            CalibrationReport.Measure after = windy.get(i);
            System.out.printf("WIND %s %s: calm %.3f, windy %.3f (%s to %s)%n", what, before.name(), before.value(),
                    after.value(), before.low(), before.high());
            double hair = (before.high() - before.low()) / 20;
            assertTrue(!before.onTarget()
                            || after.value() >= before.low() - hair && after.value() <= before.high() + hair,
                    what + ": " + before + " in a calm, " + after + " in the wind");
        }
    }
}
