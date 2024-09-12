package org.merrihurst.subtletungsten.simulate;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.merrihurst.subtletungsten.model.MatchType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import java.util.Arrays;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The aim is to notice if algorithmic changes affect determinism/results. As long as they're sensible cricket numbers it's OK to just update the assertiong
 */
@RunWith(SpringRunner.class)
@SpringBootTest
public class InningsSimulatorDeterminismTest {
    @Autowired
    InningsSimulator inningsSimulator;

    @Test
    public void test_test() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.TEST);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();

        assertEquals(296.126, Arrays.stream(runs).average().getAsDouble());
        assertEquals(98.526, Arrays.stream(overs).average().getAsDouble());
        assertEquals(620, Arrays.stream(runs).max().getAsInt());
        assertEquals(194, Arrays.stream(overs).max().getAsInt());
        assertEquals(91, Arrays.stream(runs).min().getAsInt());
        assertEquals(30, Arrays.stream(overs).min().getAsInt());
    }

    @Test
    public void test_f50() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.FIFTY_OVER);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();

        assertEquals(295.889, Arrays.stream(runs).average().getAsDouble());
        assertEquals(46.891, Arrays.stream(overs).average().getAsDouble());
        assertEquals(397, Arrays.stream(runs).max().getAsInt());
        assertEquals(50, Arrays.stream(overs).max().getAsInt());
        assertEquals(64, Arrays.stream(runs).min().getAsInt());
        assertEquals(16, Arrays.stream(overs).min().getAsInt());
    }

    @Test
    public void test_t20() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.TWENTY_OVER);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();

        assertEquals(127.894, Arrays.stream(runs).average().getAsDouble());
        assertEquals(19.481, Arrays.stream(overs).average().getAsDouble());
        assertEquals(186, Arrays.stream(runs).max().getAsInt());
        assertEquals(20, Arrays.stream(overs).max().getAsInt());
        assertEquals(50, Arrays.stream(runs).min().getAsInt());
        assertEquals(9, Arrays.stream(overs).min().getAsInt());
    }

}