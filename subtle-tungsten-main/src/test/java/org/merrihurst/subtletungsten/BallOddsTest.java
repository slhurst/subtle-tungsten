package org.merrihurst.subtletungsten;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    /** Share of scoring balls going for 1, 2, 3, 4 and 6 in each format, matching the tables in {@link BallOdds} */
    @Test
    void runDistributionPerFormat() {
        assertDistribution(MatchType.TEST, 118, 64, 20, 2, 30, 2);
        assertDistribution(MatchType.FIFTY_OVER, 150, 82, 20, 5, 35, 8);
        assertDistribution(MatchType.TWENTY_OVER, 80, 42, 11, 2, 17, 8);
    }

    private static void assertDistribution(MatchType matchType, int outOf, int ones, int twos, int threes, int fours,
                                           int sixes) {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(11);
        int[] counts = new int[7];
        int scoring = 0;
        for (int i = 0; i < 400_000; i++) {
            int runs = BallOdds.of(matchType).runs(random, 0);
            if (runs > 0) {
                counts[runs]++;
                scoring++;
            }
        }
        int[] expected = {0, ones, twos, threes, fours, 0, sixes};
        for (int runs : new int[]{1, 2, 3, 4, 6}) {
            // Over 100,000 scoring balls, 0.01 is several standard deviations even for the commonest outcome
            assertEquals((double) expected[runs] / outOf, (double) counts[runs] / scoring, 0.01, matchType + " " + runs + "s");
        }
    }

    /** Wickets clamp at edge 60 and -100, runs at 60 and -60; beyond those, the same seed gives the same balls */
    @Test
    void extremeEdgesAreClamped() {
        for (MatchType matchType : MatchType.values()) {
            assertEquals(outcomes(matchType, 60), outcomes(matchType, 1_000), matchType + " high");
            assertEquals(outcomes(matchType, -100), outcomes(matchType, -1_000), matchType + " low");
        }
    }

    private static String outcomes(MatchType matchType, double edge) {
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(13);
        BallOdds odds = BallOdds.of(matchType);
        StringBuilder balls = new StringBuilder();
        for (int i = 0; i < 10_000; i++) {
            balls.append(odds.wicket(random, edge) ? 'W' : (char) ('0' + odds.runs(random, edge)));
        }
        return balls.toString();
    }
}
