package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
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

        assertEquals(300.76, Arrays.stream(runs).average().getAsDouble());
        assertEquals(99.257, Arrays.stream(overs).average().getAsDouble());
        assertEquals(657, Arrays.stream(runs).max().getAsInt());
        assertEquals(202, Arrays.stream(overs).max().getAsInt());
        assertEquals(95, Arrays.stream(runs).min().getAsInt());
        assertEquals(28, Arrays.stream(overs).min().getAsInt());
    }

    @Test
    public void test_f50() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.FIFTY_OVER);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();

        assertEquals(297.801, Arrays.stream(runs).average().getAsDouble());
        assertEquals(47.231, Arrays.stream(overs).average().getAsDouble());
        assertEquals(410, Arrays.stream(runs).max().getAsInt());
        assertEquals(50, Arrays.stream(overs).max().getAsInt());
        assertEquals(92, Arrays.stream(runs).min().getAsInt());
        assertEquals(17, Arrays.stream(overs).min().getAsInt());
    }

    @Test
    public void test_t20() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.TWENTY_OVER);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();

        assertEquals(127.699, Arrays.stream(runs).average().getAsDouble());
        assertEquals(19.478, Arrays.stream(overs).average().getAsDouble());
        assertEquals(180, Arrays.stream(runs).max().getAsInt());
        assertEquals(20, Arrays.stream(overs).max().getAsInt());
        assertEquals(56, Arrays.stream(runs).min().getAsInt());
        assertEquals(9, Arrays.stream(overs).min().getAsInt());
    }

}