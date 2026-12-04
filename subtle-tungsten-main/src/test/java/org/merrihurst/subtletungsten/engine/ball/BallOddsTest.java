package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    @Test
    void neutralApproachChangesNothing() {
        assertEquals(BallOdds.Approach.NEUTRAL, BallOdds.Approach.of(BattingAggression.NEUTRAL, 0));
        assertEquals(BallOdds.Approach.NEUTRAL, BallOdds.Approach.of(BattingAggression.NEUTRAL, 100));
    }

    @Test
    void abilityDecidesHowMuchAnApproachHelpsOrCosts() {
        BallOdds.Approach poorAttack = BallOdds.Approach.of(BattingAggression.ATTACK, 0);
        BallOdds.Approach goodAttack = BallOdds.Approach.of(BattingAggression.ATTACK, 100);
        assertTrue(goodAttack.wicketFactor() < poorAttack.wicketFactor() && poorAttack.wicketFactor() > 1);
        assertTrue(goodAttack.wicketFactor() > 1, "even the best attackers get out more");
        assertTrue(goodAttack.scoringFactor() > poorAttack.scoringFactor() && poorAttack.scoringFactor() > 1);
        assertTrue(goodAttack.boundaryFactor() > poorAttack.boundaryFactor() && poorAttack.boundaryFactor() > 1);

        BallOdds.Approach poorDefence = BallOdds.Approach.of(BattingAggression.DEFEND, 0);
        BallOdds.Approach goodDefence = BallOdds.Approach.of(BattingAggression.DEFEND, 100);
        assertTrue(goodDefence.wicketFactor() < poorDefence.wicketFactor() && poorDefence.wicketFactor() < 1);
        assertTrue(goodDefence.scoringFactor() > poorDefence.scoringFactor() && goodDefence.scoringFactor() < 1);
        assertTrue(goodDefence.boundaryFactor() > poorDefence.boundaryFactor() && goodDefence.boundaryFactor() < 1);

        assertEquals(BallOdds.Approach.of(BattingAggression.ATTACK, 100), BallOdds.Approach.of(BattingAggression.ATTACK, 150),
                "abilities outside 0-100 are clamped");
    }

    @Test
    void eachApproachUsesTheAbilityThatSuitsIt() {
        BattingAttributes batting = new BattingAttributes(50, 50, 50, 90, 10, BattingHand.RIGHT);
        assertEquals(BallOdds.Approach.of(BattingAggression.ATTACK, 90), BallOdds.Approach.of(BattingAggression.ATTACK, batting));
        assertEquals(BallOdds.Approach.of(BattingAggression.DEFEND, 10), BallOdds.Approach.of(BattingAggression.DEFEND, batting));
        assertEquals(BallOdds.Approach.NEUTRAL, BallOdds.Approach.of(BattingAggression.NEUTRAL, batting));
    }

    /** Scaling the boundaries' share leaves the other outcomes in the same proportions to each other */
    @Test
    void boundaryFactorScalesOnlyFoursAndSixes() {
        BallOdds.Approach doubleBoundaries = new BallOdds.Approach(1, 1, 2);
        RandomGenerator random = RandomGeneratorFactory.getDefault().create(17);
        int[] counts = new int[7];
        int scoring = 0;
        for (int i = 0; i < 400_000; i++) {
            int runs = BallOdds.of(MatchType.TEST).runs(random, 0, doubleBoundaries);
            if (runs > 0) {
                counts[runs]++;
                scoring++;
            }
        }
        // TEST: 6s 2, 4s 30, 3s 2, 2s 20, 1s 64 out of 118; doubled boundaries make it 4, 60, 2, 20, 64 out of 150
        int[] expected = {0, 64, 20, 2, 60, 0, 4};
        for (int runs : new int[]{1, 2, 3, 4, 6}) {
            assertEquals(expected[runs] / 150.0, (double) counts[runs] / scoring, 0.01, runs + "s");
        }
    }

    @Test
    void gettingSetFadesOverTheFirstThirtyBalls() {
        for (MatchType matchType : MatchType.values()) {
            BallOdds odds = BallOdds.of(matchType);
            BallOdds.Approach firstBall = odds.whenFaced(BallOdds.Approach.NEUTRAL, 0);
            BallOdds.Approach fifteenthBall = odds.whenFaced(BallOdds.Approach.NEUTRAL, 14);
            BallOdds.Approach set = odds.whenFaced(BallOdds.Approach.NEUTRAL, BallOdds.BALLS_TO_GET_SET);
            assertEquals(BallOdds.NEW_BATTER_WICKET_RISK, firstBall.wicketFactor() / set.wicketFactor(), 1e-9);
            assertEquals(BallOdds.NEW_BATTER_SCORING, firstBall.scoringFactor() / set.scoringFactor(), 1e-9);
            assertTrue(firstBall.wicketFactor() > fifteenthBall.wicketFactor()
                    && fifteenthBall.wicketFactor() > set.wicketFactor(), matchType.toString());
            assertTrue(firstBall.scoringFactor() < fifteenthBall.scoringFactor()
                    && fifteenthBall.scoringFactor() < set.scoringFactor(), matchType.toString());
            assertEquals(set, odds.whenFaced(BallOdds.Approach.NEUTRAL, 500));
            assertEquals(1, firstBall.boundaryFactor());
        }
    }

    @Test
    void setBattersAreBetterThanAverageAndNewOnesWorse() {
        for (MatchType matchType : MatchType.values()) {
            BallOdds odds = BallOdds.of(matchType);
            BallOdds.Approach firstBall = odds.whenFaced(BallOdds.Approach.NEUTRAL, 0);
            BallOdds.Approach set = odds.whenFaced(BallOdds.Approach.NEUTRAL, BallOdds.BALLS_TO_GET_SET);
            assertTrue(set.wicketFactor() < 1 && firstBall.wicketFactor() > 1, matchType + ": " + firstBall + ", " + set);
            assertTrue(set.scoringFactor() > 1 && firstBall.scoringFactor() < 1, matchType + ": " + firstBall + ", " + set);
        }
    }

    @Test
    void gettingSetScalesTheChosenApproach() {
        BallOdds odds = BallOdds.of(MatchType.TEST);
        BallOdds.Approach attack = BallOdds.Approach.of(BattingAggression.ATTACK, 50);
        BallOdds.Approach newNeutral = odds.whenFaced(BallOdds.Approach.NEUTRAL, 0);
        BallOdds.Approach newAttacker = odds.whenFaced(attack, 0);
        assertEquals(attack.wicketFactor() * newNeutral.wicketFactor(), newAttacker.wicketFactor(), 1e-9);
        assertEquals(attack.scoringFactor() * newNeutral.scoringFactor(), newAttacker.scoringFactor(), 1e-9);
        assertEquals(attack.boundaryFactor(), newAttacker.boundaryFactor());
    }
}
