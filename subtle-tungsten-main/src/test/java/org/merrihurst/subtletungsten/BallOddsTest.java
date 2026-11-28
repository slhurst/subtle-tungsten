package org.merrihurst.subtletungsten;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BallOddsTest {

    @Test
    void everyNumberOfRunsHappensInEveryFormat() {
        for (MatchType matchType : MatchType.values()) {
            RandomGenerator random = RandomGeneratorFactory.getDefault().create(5);
            int[] counts = new int[7];
            for (int i = 0; i < 100_000; i++) {
                counts[BallOdds.of(matchType).runs(random, 0)]++;
            }
            for (int runs : new int[]{0, 1, 2, 3, 4, 6}) {
                assertTrue(counts[runs] > 0, matchType + " never gave " + runs);
            }
        }
    }
}
