package org.merrihurst.subtletungsten;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttributeBasedBallCalculatorTest {

    private static final int BALLS = 100_000;

    private static final Player SEAMER = new Player("Seamer", new BattingAttributes(10),
            new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM));
    private static final Player SPINNER = new Player("Spinner", new BattingAttributes(10),
            new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN));

    private static Player batter(int seam, int spin, int aggressive, int defensive) {
        return new Player("Batter", new BattingAttributes(70, seam, spin, aggressive, defensive, BattingHand.RIGHT),
                new BowlingAttributes(5));
    }

    private record Totals(int wickets, int runs) {
    }

    private static Totals bowl(Player bowler, Player batter, MatchType matchType) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(bowler, batter, matchType);
            runs += ball.runs();
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs);
    }

    @Test
    void matchesProbabilityBasedWhenSpecificAbilitiesEqualOverall() {
        Player batter = new Player("Batter", new BattingAttributes(70), new BowlingAttributes(5));
        for (MatchType matchType : MatchType.values()) {
            AttributeBasedBallCalculator attributeBased = new AttributeBasedBallCalculator(7);
            ProbabilityBasedBallCalculator probabilityBased = new ProbabilityBasedBallCalculator(7);
            for (int i = 0; i < 10_000; i++) {
                assertEquals(probabilityBased.calculateBall(SEAMER, batter, matchType),
                        attributeBased.calculateBall(SEAMER, batter, matchType));
            }
        }
    }

    @Test
    void seamAbilityCountsAgainstSeamAndSpinAbilityAgainstSpin() {
        Player goodAgainstSeam = batter(95, 40, 70, 70);
        Totals vsSeam = bowl(SEAMER, goodAgainstSeam, MatchType.TEST);
        Totals vsSpin = bowl(SPINNER, goodAgainstSeam, MatchType.TEST);
        assertTrue(vsSeam.wickets() < vsSpin.wickets(), "seam " + vsSeam + " vs spin " + vsSpin);
        assertTrue(vsSeam.runs() > vsSpin.runs(), "seam " + vsSeam + " vs spin " + vsSpin);
    }

    @Test
    void defensiveBattersSurviveLongerInTests() {
        Totals defensive = bowl(SEAMER, batter(70, 70, 50, 95), MatchType.TEST);
        Totals aggressive = bowl(SEAMER, batter(70, 70, 95, 50), MatchType.TEST);
        assertTrue(defensive.wickets() < aggressive.wickets(), "defensive " + defensive + " vs aggressive " + aggressive);
        assertTrue(defensive.runs() < aggressive.runs(), "defensive " + defensive + " vs aggressive " + aggressive);
    }

    @Test
    void aggressiveBattersSurviveLongerInTwentyOver() {
        Totals defensive = bowl(SEAMER, batter(70, 70, 50, 95), MatchType.TWENTY_OVER);
        Totals aggressive = bowl(SEAMER, batter(70, 70, 95, 50), MatchType.TWENTY_OVER);
        assertTrue(aggressive.wickets() < defensive.wickets(), "defensive " + defensive + " vs aggressive " + aggressive);
    }

    @Test
    void fasterBowlersTakeMoreWickets() {
        Player batter = batter(70, 70, 70, 70);
        Player quick = new Player("Quick", new BattingAttributes(10),
                new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM, 95));
        Totals quicker = bowl(quick, batter, MatchType.TEST);
        Totals typical = bowl(SEAMER, batter, MatchType.TEST);
        assertTrue(quicker.wickets() > typical.wickets(), "quicker " + quicker + " vs typical " + typical);
    }

    @Test
    void longerFormatsFavourDefence() {
        assertEquals(0.2, AttributeBasedBallCalculator.aggression(MatchType.TEST));
        assertEquals(0.5, AttributeBasedBallCalculator.aggression(MatchType.FIFTY_OVER));
        assertEquals(0.8, AttributeBasedBallCalculator.aggression(MatchType.TWENTY_OVER));
    }

    @Test
    void fiftyOverWeighsDefenceAndAggressionEqually() {
        Totals defensive = bowl(SEAMER, batter(70, 70, 50, 95), MatchType.FIFTY_OVER);
        Totals aggressive = bowl(SEAMER, batter(70, 70, 95, 50), MatchType.FIFTY_OVER);
        // Same approach score, so survival should match to within sampling noise (about 2,800 wickets, so one
        // standard deviation is about 2%); scoring still favours aggression
        double wicketRatio = (double) aggressive.wickets() / defensive.wickets();
        assertTrue(wicketRatio > 0.9 && wicketRatio < 1.1, "wicket ratio " + wicketRatio);
        assertTrue(aggressive.runs() > defensive.runs(), "defensive " + defensive + " vs aggressive " + aggressive);
    }

    @Test
    void strongSeamPlayGivesAMeaningfulEdge() {
        // A 25-point edge on both survival and scoring: the expected ratios are 0.75 for wickets (factor 1 - edge/100)
        // and 1.125 for runs (1 + edge/200). The bounds allow several standard deviations of sampling noise (about
        // 1,700 wickets and 25,000 scoring balls), so they only fail if the size of the effect changes.
        Totals strong = bowl(SEAMER, batter(95, 70, 95, 95), MatchType.TEST);
        Totals average = bowl(SEAMER, batter(70, 70, 70, 70), MatchType.TEST);
        double wicketRatio = (double) strong.wickets() / average.wickets();
        double runRatio = (double) strong.runs() / average.runs();
        assertTrue(wicketRatio > 0.65 && wicketRatio < 0.85, "wicket ratio " + wicketRatio);
        assertTrue(runRatio > 1.07 && runRatio < 1.18, "run ratio " + runRatio);
    }
}
