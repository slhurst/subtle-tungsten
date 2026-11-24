package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The aim is to notice if algorithmic changes affect determinism/results. As long as they're sensible cricket numbers it's OK to just update the assertions
 */
@SpringBootTest
class InningsSimulatorDeterminismTest {
    @Autowired
    InningsSimulator inningsSimulator;

    @Test
    void test_test() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.TEST);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();

        assertEquals(299.982, Arrays.stream(runs).average().getAsDouble());
        assertEquals(99.674, Arrays.stream(overs).average().getAsDouble());
        assertEquals(651, Arrays.stream(runs).max().getAsInt());
        assertEquals(199, Arrays.stream(overs).max().getAsInt());
        assertEquals(76, Arrays.stream(runs).min().getAsInt());
        assertEquals(31, Arrays.stream(overs).min().getAsInt());
    }

    @Test
    void test_f50() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.FIFTY_OVER);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();

        assertEquals(297.467, Arrays.stream(runs).average().getAsDouble());
        assertEquals(46.683, Arrays.stream(overs).average().getAsDouble());
        assertEquals(415, Arrays.stream(runs).max().getAsInt());
        assertEquals(50, Arrays.stream(overs).max().getAsInt());
        assertEquals(109, Arrays.stream(runs).min().getAsInt());
        assertEquals(20, Arrays.stream(overs).min().getAsInt());
    }

    @Test
    void test_t20() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.TWENTY_OVER);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();

        assertEquals(124.601, Arrays.stream(runs).average().getAsDouble());
        assertEquals(19.208, Arrays.stream(overs).average().getAsDouble());
        assertEquals(195, Arrays.stream(runs).max().getAsInt());
        assertEquals(20, Arrays.stream(overs).max().getAsInt());
        assertEquals(38, Arrays.stream(runs).min().getAsInt());
        assertEquals(9, Arrays.stream(overs).min().getAsInt());
    }

}