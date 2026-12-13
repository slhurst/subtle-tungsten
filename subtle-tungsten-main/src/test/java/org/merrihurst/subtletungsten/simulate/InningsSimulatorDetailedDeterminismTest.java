package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Like {@link InningsSimulatorDeterminismTest}, for the detailed mode: pitches and grounds drawn, and every ball aimed
 * and landed.
 * As there, if the numbers are still sensible cricket it's OK to update them.
 */
@SpringBootTest
class InningsSimulatorDetailedDeterminismTest {

    @Autowired
    InningsSimulator inningsSimulator;

    private void assertResults(MatchType matchType, double runsAverage, double oversAverage, int maxRuns, int minRuns,
                               double onTarget) throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper result = inningsSimulator.detailedAnalysis(100, matchType,
                InningsSimulatorDeterminismTest.SOUTH_AFRICA, InningsSimulatorDeterminismTest.ENGLAND);

        assertEquals(runsAverage, Arrays.stream(result.runs()).average().orElseThrow());
        assertEquals(oversAverage, Arrays.stream(result.overs()).average().orElseThrow());
        assertEquals(maxRuns, Arrays.stream(result.runs()).max().orElseThrow());
        assertEquals(minRuns, Arrays.stream(result.runs()).min().orElseThrow());
        assertEquals(onTarget, result.report().landings().onTargetShare(), 0.001);
    }

    @Test
    void testInningsAreTheSameEveryTime() throws ExecutionException, InterruptedException {
        assertResults(MatchType.TEST, 336.9, 100.58, 536, 104, 60.252);
    }

    @Test
    void fiftyOverInningsAreTheSameEveryTime() throws ExecutionException, InterruptedException {
        assertResults(MatchType.FIFTY_OVER, 298.49, 46.98, 433, 66, 63.368);
    }

    @Test
    void twentyOverInningsAreTheSameEveryTime() throws ExecutionException, InterruptedException {
        assertResults(MatchType.TWENTY_OVER, 167.98, 19.67, 228, 76, 65.044);
    }
}
