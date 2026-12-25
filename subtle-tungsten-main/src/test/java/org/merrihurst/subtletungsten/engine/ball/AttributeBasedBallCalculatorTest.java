package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BowlingPlan;
import org.merrihurst.subtletungsten.engine.BowlingSituation;
import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.TargetChooser;
import org.merrihurst.subtletungsten.engine.WeatherForecast;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttributeBasedBallCalculatorTest {

    private static final int BALLS = 100_000;

    /** No longer new and not yet soft, so the ball's age makes no difference. */
    private static final int NEUTRAL_BALL = AttributeBasedBallCalculator.NEW_BALL_OVERS;

    /** Soft, but not yet old enough to reverse swing. */
    private static final int SOFT_BALL = 30;

    private static final Player SEAMER = Players.named("Seamer").batting(10)
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM).build();
    private static final Player SPINNER = Players.named("Spinner").batting(10)
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).build();

    private static Player batter(int seam, int spin, int aggressive, int defensive) {
        return Players.named("Batter")
                .batting(new BattingAttributes(70, seam, spin, aggressive, defensive, BattingHand.RIGHT)).bowling(5)
                .build();
    }

    private record Totals(int wickets, int runs, int boundaries) {
    }

    private static Totals bowl(Player bowler, Player batter, MatchType matchType) {
        return bowl(bowler, batter, matchType, BattingAggression.NEUTRAL);
    }

    private static Totals bowl(Player bowler, Player batter, MatchType matchType, BattingAggression aggression) {
        return bowl(bowler, batter, matchType, aggression, PitchAttributes.MIDWAY);
    }

    private static Totals bowl(Player bowler, Player batter, PitchAttributes pitch) {
        return bowl(bowler, batter, MatchType.TEST, BattingAggression.NEUTRAL, pitch);
    }

    private static Totals bowl(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                               PitchAttributes pitch) {
        return bowl(bowler, batter, matchType, aggression, pitch, Temperament.BALLS_TO_GET_SET);
    }

    private static Totals bowl(Player bowler, Player batter, int ballsFaced) {
        return bowl(bowler, batter, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY, ballsFaced);
    }

    private static Totals bowl(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                               PitchAttributes pitch, int ballsFaced) {
        return bowl(bowler, batter, matchType, aggression, pitch, ballsFaced, NEUTRAL_BALL);
    }

    private static Totals bowlWithBall(Player bowler, Player batter, int ballAge) {
        return bowl(bowler, batter, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY,
                Temperament.BALLS_TO_GET_SET, ballAge);
    }

    private static Totals bowl(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                               PitchAttributes pitch, int ballsFaced, int ballAge) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        int boundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(Delivery.of(bowler, batter, matchType)
                    .withAggression(aggression).withPitch(pitch).withBallsFaced(ballsFaced).withBallAge(ballAge));
            runs += ball.runs();
            if (ball.runs() >= 4) boundaries++;
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs, boundaries);
    }

    @Test
    void matchesProbabilityBasedWhenSpecificAbilitiesEqualOverall() {
        Player batter = Players.named("Batter").batting(70).bowling(5).build();
        for (MatchType matchType : MatchType.values()) {
            AttributeBasedBallCalculator attributeBased = new AttributeBasedBallCalculator(7);
            ProbabilityBasedBallCalculator probabilityBased = new ProbabilityBasedBallCalculator(7);
            for (int i = 0; i < 10_000; i++) {
                Delivery delivery = Delivery.of(SEAMER, batter, matchType).withBallsFaced(i % 40);
                assertEquals(probabilityBased.calculateBall(delivery), attributeBased.calculateBall(delivery));
            }
        }
    }

    private static Totals bowlTired(Player bowler, Player batter, double fatigue) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        int boundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(Delivery.of(bowler, batter, MatchType.TEST)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET).withFatigue(fatigue));
            runs += ball.runs();
            if (ball.runs() >= 4) boundaries++;
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs, boundaries);
    }

    @Test
    void tiredBowlerTakesFewerWicketsAndConcedesMore() {
        Player batter = batter(70, 70, 70, 70);
        Totals fresh = bowlTired(SEAMER, batter, 0);
        Totals tired = bowlTired(SEAMER, batter, 10);
        assertTrue(tired.wickets() < fresh.wickets(), "tired " + tired + " vs fresh " + fresh);
        assertTrue(tired.runs() > fresh.runs(), "tired " + tired + " vs fresh " + fresh);
    }

    private static Totals bowlUnderPressure(Player bowler, Player batter, Pressure pressure) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        int boundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(Delivery.of(bowler, batter, MatchType.FIFTY_OVER)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET).withPressure(pressure));
            runs += ball.runs();
            if (ball.runs() >= 4) boundaries++;
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs, boundaries);
    }

    @Test
    void aRunOfDotBallsTakesMoreWicketsAndASettledPartnershipFewer() {
        Player batter = batter(70, 70, 70, 70);
        Totals calm = bowlUnderPressure(SEAMER, batter, Pressure.NONE);
        Totals pressed = bowlUnderPressure(SEAMER, batter, new Pressure(12, 0));
        Totals settled = bowlUnderPressure(SEAMER, batter, new Pressure(0, 100));
        assertTrue(pressed.wickets() > calm.wickets(), "pressed " + pressed + " vs calm " + calm);
        assertTrue(settled.wickets() < calm.wickets(), "settled " + settled + " vs calm " + calm);
    }

    @Test
    void freshBowlerBowlsAsBeforeFatigueCounted() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowl(SEAMER, batter, Temperament.BALLS_TO_GET_SET), bowlTired(SEAMER, batter, 0));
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
        Player quick = Players.named("Quick").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM, 95)
                .build();
        Totals quicker = bowl(quick, batter, MatchType.TEST);
        Totals typical = bowl(SEAMER, batter, MatchType.TEST);
        assertTrue(quicker.wickets() > typical.wickets(), "quicker " + quicker + " vs typical " + typical);
    }

    @Test
    void spinnersTakeMoreWicketsTheMoreWornThePitch() {
        Player batter = batter(70, 70, 70, 70);
        Totals fresh = bowl(SPINNER, batter, PitchAttributes.FRESH);
        Totals midway = bowl(SPINNER, batter, PitchAttributes.MIDWAY);
        Totals worn = bowl(SPINNER, batter, PitchAttributes.WORN);
        assertTrue(fresh.wickets() < midway.wickets() && midway.wickets() < worn.wickets(),
                "fresh " + fresh + ", midway " + midway + ", worn " + worn);
        assertTrue(fresh.runs() > midway.runs() && midway.runs() > worn.runs(),
                "fresh " + fresh + ", midway " + midway + ", worn " + worn);
    }

    @Test
    void seamersTakeMoreWicketsTheFresherThePitch() {
        Player batter = batter(70, 70, 70, 70);
        // Uneven bounce and spin held at midway, so only seam movement changes
        Totals worn = bowl(SEAMER, batter, new PitchAttributes(20, 35, 40));
        Totals midway = bowl(SEAMER, batter, PitchAttributes.MIDWAY);
        Totals fresh = bowl(SEAMER, batter, new PitchAttributes(70, 35, 40));
        assertTrue(worn.wickets() < midway.wickets() && midway.wickets() < fresh.wickets(),
                "worn " + worn + ", midway " + midway + ", fresh " + fresh);
        assertTrue(worn.runs() > midway.runs() && midway.runs() > fresh.runs(),
                "worn " + worn + ", midway " + midway + ", fresh " + fresh);
    }

    @Test
    void spinnersDontCareHowMuchThePitchSeams() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowl(SPINNER, batter, new PitchAttributes(20, 35, 40)),
                bowl(SPINNER, batter, new PitchAttributes(70, 35, 40)));
    }

    @Test
    void seamersDontCareHowMuchThePitchTurns() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowl(SEAMER, batter, new PitchAttributes(45, 35, 10)),
                bowl(SEAMER, batter, new PitchAttributes(45, 35, 70)));
    }

    @Test
    void battingIsHarderTheMoreUnevenTheBounce() {
        Player batter = batter(70, 70, 70, 70);
        for (Player bowler : new Player[]{SEAMER, SPINNER}) {
            Totals even = bowl(bowler, batter, new PitchAttributes(45, 10, 40));
            Totals midway = bowl(bowler, batter, PitchAttributes.MIDWAY);
            Totals uneven = bowl(bowler, batter, new PitchAttributes(45, 60, 40));
            assertTrue(even.wickets() < midway.wickets() && midway.wickets() < uneven.wickets(),
                    bowler.name() + ": even " + even + ", midway " + midway + ", uneven " + uneven);
            assertTrue(even.runs() > midway.runs() && midway.runs() > uneven.runs(),
                    bowler.name() + ": even " + even + ", midway " + midway + ", uneven " + uneven);
        }
    }

    private static Player batter(BattingHand hand) {
        return Players.named("Batter").batting(70, hand).bowling(5).build();
    }

    @Test
    void spinnersAreHarderToFaceWhenTurningTheBallAway() {
        // The off-spinner turns the ball away from the left-hander and into the right-hander
        Totals away = bowl(SPINNER, batter(BattingHand.LEFT), MatchType.TEST);
        Totals in = bowl(SPINNER, batter(BattingHand.RIGHT), MatchType.TEST);
        assertTrue(away.wickets() > in.wickets(), "away " + away + " vs in " + in);
        assertTrue(away.runs() < in.runs(), "away " + away + " vs in " + in);
    }

    @Test
    void seamersDontCareWhichHandTheBatterUses() {
        assertEquals(bowl(SEAMER, batter(BattingHand.LEFT), MatchType.TEST),
                bowl(SEAMER, batter(BattingHand.RIGHT), MatchType.TEST));
    }

    @Test
    void seamersDoAboutAsWellOverAWholeMatchAsOnAMidwayPitch() {
        assertAboutAsGoodOverAWholeMatch(SEAMER);
    }

    @Test
    void spinnersDoAboutAsWellOverAWholeMatchAsOnAMidwayPitch() {
        assertAboutAsGoodOverAWholeMatch(SPINNER);
    }

    /**
     * Each pitch is bowled on with the same seed, so most of the sampling noise is shared and the totals only differ
     * by how the pitch shifts the odds. Those shifts are linear in the pitch's attributes, so over a pitch
     * wearing evenly from fresh to worn they cancel out.
     */
    private static void assertAboutAsGoodOverAWholeMatch(Player bowler) {
        Player batter = batter(70, 70, 70, 70);
        int wickets = 0;
        int runs = 0;
        int stages = 11;
        for (int i = 0; i < stages; i++) {
            Totals totals = bowl(bowler, batter, PitchAttributes.at(i / (stages - 1.0)));
            wickets += totals.wickets();
            runs += totals.runs();
        }
        Totals midway = bowl(bowler, batter, PitchAttributes.MIDWAY);
        double wicketRatio = (double) wickets / (stages * midway.wickets());
        double runRatio = (double) runs / (stages * midway.runs());
        assertTrue(wicketRatio > 0.97 && wicketRatio < 1.03, bowler.name() + " wicket ratio " + wicketRatio);
        assertTrue(runRatio > 0.99 && runRatio < 1.01, bowler.name() + " run ratio " + runRatio);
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

    @Test
    void attackingScoresMoreAndRisksMoreWickets() {
        Player batter = batter(70, 70, 70, 70);
        for (MatchType matchType : MatchType.values()) {
            Totals neutral = bowl(SEAMER, batter, matchType);
            Totals attack = bowl(SEAMER, batter, matchType, BattingAggression.ATTACK);
            assertTrue(attack.runs() > neutral.runs(), matchType + " attack " + attack + " vs neutral " + neutral);
            assertTrue(attack.wickets() > neutral.wickets(), matchType + " attack " + attack + " vs neutral " + neutral);
            assertTrue((double) attack.boundaries() / neutral.boundaries() > (double) attack.runs() / neutral.runs(),
                    matchType + ": boundaries should rise faster than runs, attack " + attack + " vs neutral " + neutral);
        }
    }

    @Test
    void aFreeHitIsSwungAtHarderThanAnAttackingBall() {
        Player batter = batter(70, 70, 70, 70);
        AttributeBasedBallCalculator attacking = new AttributeBasedBallCalculator(42);
        AttributeBasedBallCalculator freeHits = new AttributeBasedBallCalculator(42);
        int attackRuns = 0;
        int attackBoundaries = 0;
        int freeHitRuns = 0;
        int freeHitBoundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            Delivery ball = Delivery.of(SEAMER, batter, MatchType.TWENTY_OVER).withAggression(BattingAggression.ATTACK)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET);
            BallResult attack = attacking.calculateBall(ball);
            BallResult freeHit = freeHits.calculateBall(ball.withFreeHit(true));
            attackRuns += attack.runs();
            attackBoundaries += attack.runs() >= 4 ? 1 : 0;
            freeHitRuns += freeHit.runs();
            freeHitBoundaries += freeHit.runs() >= 4 ? 1 : 0;
        }
        assertTrue(freeHitRuns > attackRuns * 1.2, freeHitRuns + " runs off free hits, " + attackRuns + " attacking");
        assertTrue(freeHitBoundaries > attackBoundaries * 1.3,
                freeHitBoundaries + " boundaries off free hits, " + attackBoundaries + " attacking");
        // A little over two runs a ball, as Approach.FREE_HIT says
        double perBall = freeHitRuns / (double) BALLS;
        assertTrue(perBall > 1.7 && perBall < 2.6, perBall + " runs a free hit");
    }

    @Test
    void defendingScoresLessAndLosesFewerWickets() {
        Player batter = batter(70, 70, 70, 70);
        for (MatchType matchType : MatchType.values()) {
            Totals neutral = bowl(SEAMER, batter, matchType);
            Totals defend = bowl(SEAMER, batter, matchType, BattingAggression.DEFEND);
            assertTrue(defend.runs() < neutral.runs(), matchType + " defend " + defend + " vs neutral " + neutral);
            assertTrue(defend.wickets() < neutral.wickets(), matchType + " defend " + defend + " vs neutral " + neutral);
            assertTrue(defend.boundaries() < neutral.boundaries(), matchType + " defend " + defend + " vs neutral " + neutral);
        }
    }

    /**
     * Compares how much attacking changes each batter's own neutral odds, so the effect of aggressive ability on
     * neutral play doesn't count.
     */
    @Test
    void betterAttackersGainMoreAndRiskLessFromAttacking() {
        Player good = batter(70, 70, 95, 70);
        Player poor = batter(70, 70, 30, 70);
        Totals goodNeutral = bowl(SEAMER, good, MatchType.TEST);
        Totals goodAttack = bowl(SEAMER, good, MatchType.TEST, BattingAggression.ATTACK);
        Totals poorNeutral = bowl(SEAMER, poor, MatchType.TEST);
        Totals poorAttack = bowl(SEAMER, poor, MatchType.TEST, BattingAggression.ATTACK);
        assertTrue((double) goodAttack.runs() / goodNeutral.runs() > (double) poorAttack.runs() / poorNeutral.runs());
        assertTrue((double) goodAttack.wickets() / goodNeutral.wickets() < (double) poorAttack.wickets() / poorNeutral.wickets());
    }

    @Test
    void betterDefendersAreSaferAndScoreMoreWhenDefending() {
        Player good = batter(70, 70, 70, 95);
        Player poor = batter(70, 70, 70, 30);
        Totals goodNeutral = bowl(SEAMER, good, MatchType.TEST);
        Totals goodDefend = bowl(SEAMER, good, MatchType.TEST, BattingAggression.DEFEND);
        Totals poorNeutral = bowl(SEAMER, poor, MatchType.TEST);
        Totals poorDefend = bowl(SEAMER, poor, MatchType.TEST, BattingAggression.DEFEND);
        assertTrue((double) goodDefend.wickets() / goodNeutral.wickets() < (double) poorDefend.wickets() / poorNeutral.wickets());
        assertTrue((double) goodDefend.runs() / goodNeutral.runs() > (double) poorDefend.runs() / poorNeutral.runs());
    }

    @Test
    void newBatterIsMoreLikelyToGetOut() {
        Player batter = batter(70, 70, 70, 70);
        Totals firstBall = bowl(SEAMER, batter, 0);
        Totals tenthBall = bowl(SEAMER, batter, 9);
        Totals set = bowl(SEAMER, batter, Temperament.BALLS_TO_GET_SET);
        assertTrue(firstBall.wickets() > tenthBall.wickets() && tenthBall.wickets() > set.wickets(),
                "first " + firstBall + ", tenth " + tenthBall + ", set " + set);
    }

    @Test
    void setBatterScoresFaster() {
        Player batter = batter(70, 70, 70, 70);
        Totals firstBall = bowl(SEAMER, batter, 0);
        Totals tenthBall = bowl(SEAMER, batter, 9);
        Totals set = bowl(SEAMER, batter, Temperament.BALLS_TO_GET_SET);
        assertTrue(firstBall.runs() < tenthBall.runs() && tenthBall.runs() < set.runs(),
                "first " + firstBall + ", tenth " + tenthBall + ", set " + set);
    }

    @Test
    void facingMoreBallsOnceSetChangesNothingUntilConcentrationSlips() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowl(SEAMER, batter, Temperament.BALLS_TO_GET_SET),
                bowl(SEAMER, batter, Temperament.CONCENTRATION_LASTS));
    }

    @Test
    void aLongInningsWearsDownConcentration() {
        Player batter = batter(70, 70, 70, 70);
        Totals fresh = bowl(SEAMER, batter, Temperament.CONCENTRATION_LASTS);
        Totals tired = bowl(SEAMER, batter, Temperament.CONCENTRATION_LASTS + 200);
        assertTrue(tired.wickets() > fresh.wickets(), "fresh " + fresh + ", tired " + tired);
    }

    @Test
    void gettingSetComesOnTopOfTheChosenApproach() {
        Player batter = batter(70, 70, 70, 70);
        Totals newAttacker = bowl(SEAMER, batter, MatchType.TEST, BattingAggression.ATTACK, PitchAttributes.MIDWAY, 0);
        Totals setAttacker = bowl(SEAMER, batter, MatchType.TEST, BattingAggression.ATTACK, PitchAttributes.MIDWAY,
                Temperament.BALLS_TO_GET_SET);
        assertTrue(newAttacker.wickets() > setAttacker.wickets(), "new " + newAttacker + " vs set " + setAttacker);
        assertTrue(newAttacker.runs() < setAttacker.runs(), "new " + newAttacker + " vs set " + setAttacker);
    }

    @Test
    void seamersTakeMoreWicketsWithTheNewBall() {
        Player batter = batter(70, 70, 70, 70);
        Totals brandNew = bowlWithBall(SEAMER, batter, 0);
        Totals sevenOvers = bowlWithBall(SEAMER, batter, 7);
        Totals noLongerNew = bowlWithBall(SEAMER, batter, NEUTRAL_BALL);
        assertTrue(brandNew.wickets() > sevenOvers.wickets() && sevenOvers.wickets() > noLongerNew.wickets(),
                "new " + brandNew + ", seven overs " + sevenOvers + ", no longer new " + noLongerNew);
        assertTrue(brandNew.runs() < sevenOvers.runs() && sevenOvers.runs() < noLongerNew.runs(),
                "new " + brandNew + ", seven overs " + sevenOvers + ", no longer new " + noLongerNew);
    }

    @Test
    void aSoftBallIsEasierToFace() {
        Player batter = batter(70, 70, 70, 70);
        Totals noLongerNew = bowlWithBall(SEAMER, batter, NEUTRAL_BALL);
        Totals soft = bowlWithBall(SEAMER, batter, SOFT_BALL);
        assertTrue(soft.wickets() < noLongerNew.wickets(), "no longer new " + noLongerNew + ", soft " + soft);
        assertTrue(soft.runs() > noLongerNew.runs(), "no longer new " + noLongerNew + ", soft " + soft);
    }

    @Test
    void spinnersDontCareHowOldTheBallIs() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowlWithBall(SPINNER, batter, 0), bowlWithBall(SPINNER, batter, 79));
    }

    private static Totals bowlWithWear(Player bowler, Player batter, int ballAge) {
        return bowlWith(bowler, batter, d -> d.withBallAge(ballAge).withWear(BallWear.of(MatchType.TEST, ballAge)),
                MatchType.TEST);
    }

    @Test
    void spinnersCannotGripANewBallButGripAnOldOneWhereItsWearCounts() {
        Player batter = batter(70, 70, 70, 70);
        Totals brandNew = bowlWithWear(SPINNER, batter, 0);
        Totals soft = bowlWithWear(SPINNER, batter, SOFT_BALL);
        Totals old = bowlWithWear(SPINNER, batter, 79);
        assertTrue(brandNew.wickets() < soft.wickets() && soft.wickets() < old.wickets(),
                "new " + brandNew + ", soft " + soft + ", old " + old);
        assertTrue(brandNew.runs() > soft.runs() && soft.runs() > old.runs(),
                "new " + brandNew + ", soft " + soft + ", old " + old);
    }

    @Test
    void aNewBallRacesOffTheBatWhereItsWearCounts() {
        Player batter = batter(70, 70, 70, 70);
        // The seamer's new-ball help is the same in both, so only the wear differs
        Totals worn = bowlWithWear(SEAMER, batter, 0);
        Totals calibrated = bowlWith(SEAMER, batter, d -> d.withBallAge(0), MatchType.TEST);
        assertTrue(worn.boundaries() > calibrated.boundaries() * 1.05, "worn " + worn + ", calibrated " + calibrated);
        Totals softWorn = bowlWithWear(SEAMER, batter, SOFT_BALL);
        Totals softCalibrated = bowlWith(SEAMER, batter, d -> d.withBallAge(SOFT_BALL), MatchType.TEST);
        assertTrue(softWorn.boundaries() < softCalibrated.boundaries(),
                "worn " + softWorn + ", calibrated " + softCalibrated);
    }

    @Test
    void aBallWhoseWearDoesNothingBowlsAsBeforeItCounted() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowlWith(SPINNER, batter, d -> d.withBallAge(0), MatchType.TEST),
                bowlWith(SPINNER, batter, d -> d.withBallAge(0).withWear(BallWear.NEUTRAL), MatchType.TEST));
        // A limited-overs ball's wear is neutral however new it is
        assertEquals(BallWear.NEUTRAL, BallWear.of(MatchType.TWENTY_OVER, 0));
    }

    @Test
    void fastBowlersReverseSwingTheOldBall() {
        Player batter = batter(70, 70, 70, 70);
        Totals soft = bowlWithBall(SEAMER, batter, SOFT_BALL);
        Totals reversing = bowlWithBall(SEAMER, batter, 50);
        Totals old = bowlWithBall(SEAMER, batter, 79);
        assertTrue(soft.wickets() < reversing.wickets() && reversing.wickets() < old.wickets(),
                "soft " + soft + ", reversing " + reversing + ", old " + old);
    }

    @Test
    void mediumPacersDontReverseSwing() {
        Player batter = batter(70, 70, 70, 70);
        Player medium = Players.named("Medium").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.MEDIUM).build();
        assertEquals(bowlWithBall(medium, batter, SOFT_BALL), bowlWithBall(medium, batter, 79));
    }

    @Test
    void theBallsAgeIsWorthMostWhenNewAndLeastWhenSoft() {
        BowlingStyle medium = BowlingStyle.MEDIUM;
        assertEquals(10, AttributeBasedBallCalculator.ballAgeRating(medium, 0));
        assertEquals(6, AttributeBasedBallCalculator.ballAgeRating(medium, 6), 1e-9);
        assertEquals(0, AttributeBasedBallCalculator.ballAgeRating(medium, 15));
        assertEquals(-2, AttributeBasedBallCalculator.ballAgeRating(medium, 20));
        assertEquals(-4, AttributeBasedBallCalculator.ballAgeRating(medium, 25));
        assertEquals(-4, AttributeBasedBallCalculator.ballAgeRating(medium, 79));
    }

    @Test
    void reverseSwingBuildsFromFortyToSixtyOversForTheQuickest() {
        for (BowlingStyle quick : new BowlingStyle[]{BowlingStyle.FAST, BowlingStyle.FAST_MEDIUM}) {
            assertEquals(-4, AttributeBasedBallCalculator.ballAgeRating(quick, 40));
            assertEquals(-1, AttributeBasedBallCalculator.ballAgeRating(quick, 50));
            assertEquals(2, AttributeBasedBallCalculator.ballAgeRating(quick, 60));
            assertEquals(2, AttributeBasedBallCalculator.ballAgeRating(quick, 79));
        }
        assertEquals(-4, AttributeBasedBallCalculator.ballAgeRating(BowlingStyle.MEDIUM_FAST, 79));
    }

    @Test
    void formCountsLikeTheSameRiseInEveryBattingAbility() {
        assertEquals(bowl(SEAMER, batter(80, 80, 80, 80), MatchType.TEST),
                bowl(SEAMER, batter(70, 70, 70, 70).withForm(10), MatchType.TEST));
        assertEquals(bowl(SEAMER, batter(80, 60, 75, 65), MatchType.TWENTY_OVER),
                bowl(SEAMER, batter(70, 50, 65, 55).withForm(10), MatchType.TWENTY_OVER));
    }

    @Test
    void batterInFormGetsOutLessAndScoresMore() {
        Player batter = batter(70, 70, 70, 70);
        Totals inForm = bowl(SEAMER, batter.withForm(10), MatchType.TEST);
        Totals outOfForm = bowl(SEAMER, batter.withForm(-10), MatchType.TEST);
        assertTrue(inForm.wickets() < outOfForm.wickets(), "in form " + inForm + " vs out of form " + outOfForm);
        assertTrue(inForm.runs() > outOfForm.runs(), "in form " + inForm + " vs out of form " + outOfForm);
    }

    @Test
    void bowlerInFormTakesMoreWicketsAndConcedesLess() {
        Player batter = batter(70, 70, 70, 70);
        Totals inForm = bowl(SPINNER.withForm(10), batter, MatchType.TEST);
        Totals outOfForm = bowl(SPINNER.withForm(-10), batter, MatchType.TEST);
        assertTrue(inForm.wickets() > outOfForm.wickets(), "in form " + inForm + " vs out of form " + outOfForm);
        assertTrue(inForm.runs() < outOfForm.runs(), "in form " + inForm + " vs out of form " + outOfForm);
        assertEquals(bowl(Players.named("Spinner").batting(10).bowling(80, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN)
                .build(), batter, MatchType.TEST),
                inForm, "form counts like the same rise in the bowling rating");
    }

    private static Totals bowlIn(Player bowler, Player batter, Weather weather) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        int boundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(Delivery.of(bowler, batter, MatchType.TWENTY_OVER)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET).withWeather(weather));
            runs += ball.runs();
            if (ball.runs() >= 4) boundaries++;
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs, boundaries);
    }

    @Test
    void neutralWeatherBowlsAsBeforeTheWeatherCounted() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowl(SEAMER, batter, MatchType.TWENTY_OVER), bowlIn(SEAMER, batter, Weather.NEUTRAL));
        assertEquals(bowl(SPINNER, batter, MatchType.TWENTY_OVER), bowlIn(SPINNER, batter, Weather.NEUTRAL));
    }

    @Test
    void seamersSwingItUnderCloudCover() {
        Player batter = batter(70, 70, 70, 70);
        Totals clear = bowlIn(SEAMER, batter, new Weather(Weather.Sky.CLEAR, false));
        Totals cloudy = bowlIn(SEAMER, batter, Weather.NEUTRAL);
        Totals overcast = bowlIn(SEAMER, batter, new Weather(Weather.Sky.OVERCAST, false));
        assertTrue(clear.wickets() < cloudy.wickets() && cloudy.wickets() < overcast.wickets(),
                "clear " + clear + ", cloudy " + cloudy + ", overcast " + overcast);
        assertTrue(clear.runs() > cloudy.runs() && cloudy.runs() > overcast.runs(),
                "clear " + clear + ", cloudy " + cloudy + ", overcast " + overcast);
    }

    @Test
    void spinnersDontCareAboutTheSky() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowlIn(SPINNER, batter, new Weather(Weather.Sky.CLEAR, false)),
                bowlIn(SPINNER, batter, new Weather(Weather.Sky.OVERCAST, false)));
    }

    @Test
    void dewMakesEveryBowlerEasierToFace() {
        Player batter = batter(70, 70, 70, 70);
        for (Player bowler : new Player[]{SEAMER, SPINNER}) {
            Totals dry = bowlIn(bowler, batter, Weather.NEUTRAL);
            Totals wet = bowlIn(bowler, batter, new Weather(Weather.Sky.CLOUDY, true));
            assertTrue(wet.wickets() < dry.wickets(), bowler.name() + ": dry " + dry + ", wet " + wet);
            assertTrue(wet.runs() > dry.runs(), bowler.name() + ": dry " + dry + ", wet " + wet);
        }
    }

    @Test
    void dewCostsSpinnersMostAndAddsToTheSky() {
        Weather dew = new Weather(Weather.Sky.CLOUDY, true);
        assertTrue(AttributeBasedBallCalculator.weatherRating(BowlingStyle.FINGER_SPIN, dew)
                < AttributeBasedBallCalculator.weatherRating(BowlingStyle.FAST, dew));
        assertEquals(AttributeBasedBallCalculator.OVERCAST_RATING + AttributeBasedBallCalculator.DEW_SEAM_RATING,
                AttributeBasedBallCalculator.weatherRating(BowlingStyle.MEDIUM, new Weather(Weather.Sky.OVERCAST, true)));
        assertEquals(0, AttributeBasedBallCalculator.weatherRating(BowlingStyle.WRIST_SPIN, Weather.NEUTRAL));
    }

    @Test
    void theSkyAveragesOutForSeamersOverManyMatches() {
        double average = WeatherForecast.CLEAR * AttributeBasedBallCalculator.CLEAR_SKY_RATING
                + WeatherForecast.OVERCAST * AttributeBasedBallCalculator.OVERCAST_RATING;
        assertEquals(0, average, 1e-9);
    }

    private record InPhase(Totals totals, Map<WicketType, Integer> dismissals) {
    }

    private static InPhase bowlInPhase(InningsPhase phase) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        Player batter = batter(70, 70, 70, 70);
        Map<WicketType, Integer> dismissals = new EnumMap<>(WicketType.class);
        int runs = 0;
        int boundaries = 0;
        int wickets = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(Delivery.of(SEAMER, batter, MatchType.FIFTY_OVER)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET).withPhase(phase));
            runs += ball.runs();
            if (ball.runs() >= 4) boundaries++;
            if (ball.wicket()) {
                wickets++;
                dismissals.merge(ball.wicketType(), 1, Integer::sum);
            }
        }
        return new InPhase(new Totals(wickets, runs, boundaries), dismissals);
    }

    @Test
    void thePowerplayGivesMoreBoundariesAndFewerCatches() {
        InPhase middle = bowlInPhase(InningsPhase.MIDDLE_OVERS);
        InPhase powerplay = bowlInPhase(InningsPhase.POWERPLAY);
        assertTrue(powerplay.totals().boundaries() > middle.totals().boundaries() * 1.3, powerplay + " vs " + middle);
        assertTrue(powerplay.totals().runs() > middle.totals().runs(), powerplay + " vs " + middle);
        assertTrue(powerplay.dismissals().get(WicketType.CAUGHT) < middle.dismissals().get(WicketType.CAUGHT) * 0.9,
                powerplay + " vs " + middle);
        // Only the catches go: what's bowled or leg before is as likely with the field up
        assertEquals(middle.dismissals().get(WicketType.BOWLED), powerplay.dismissals().get(WicketType.BOWLED), 60,
                powerplay + " vs " + middle);
    }

    @Test
    void theDeathOversGiveMoreCatches() {
        InPhase middle = bowlInPhase(InningsPhase.MIDDLE_OVERS);
        InPhase death = bowlInPhase(InningsPhase.DEATH_OVERS);
        assertTrue(death.dismissals().get(WicketType.CAUGHT) > middle.dismissals().get(WicketType.CAUGHT) * 1.4,
                death + " vs " + middle);
        assertEquals(middle.dismissals().get(WicketType.BOWLED), death.dismissals().get(WicketType.BOWLED), 60,
                death + " vs " + middle);
    }

    private static Player seamer(int accuracy, int movement) {
        return Players.named("Seamer").batting(10)
                .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM).accuracy(accuracy).movement(movement).build();
    }

    private static Player spinner(int movement) {
        return Players.named("Spinner").batting(10)
                .bowling(70, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).movement(movement).build();
    }

    @Test
    void bowlersAsAccurateAndMovingTheBallAsTheirOverallRatingBowlAsBefore() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowl(SEAMER, batter, PitchAttributes.FRESH), bowl(seamer(70, 70), batter, PitchAttributes.FRESH));
        assertEquals(bowlWithBall(SEAMER, batter, 0), bowlWithBall(seamer(70, 70), batter, 0));
        assertEquals(bowlIn(SEAMER, batter, new Weather(Weather.Sky.OVERCAST, true)),
                bowlIn(seamer(70, 70), batter, new Weather(Weather.Sky.OVERCAST, true)));
        assertEquals(bowl(SPINNER, batter, PitchAttributes.WORN), bowl(spinner(70), batter, PitchAttributes.WORN));
    }

    @Test
    void deathBowlingOnlyCountsInTheDeathOvers() {
        BowlingAttributes deathBowler = new BowlingAttributes(70).withStaminaAndDeath(70, 86);
        assertEquals(16 * AttributeBasedBallCalculator.DEATH_WEIGHT,
                AttributeBasedBallCalculator.deathRating(deathBowler, InningsPhase.DEATH_OVERS), 1e-9);
        assertEquals(0, AttributeBasedBallCalculator.deathRating(deathBowler, InningsPhase.MIDDLE_OVERS));
        assertEquals(0, AttributeBasedBallCalculator.deathRating(deathBowler, InningsPhase.NONE));
        assertEquals(0, AttributeBasedBallCalculator.deathRating(new BowlingAttributes(70), InningsPhase.DEATH_OVERS));
    }

    @Test
    void deathBowlersAreHarderToScoreOffAtTheDeath() {
        Player batter = batter(70, 70, 70, 70);
        Player death = Players.named("Death").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM)
                .death(90).build();
        Totals atTheDeath = bowlInPhase(death, batter, InningsPhase.DEATH_OVERS);
        Totals usual = bowlInPhase(SEAMER, batter, InningsPhase.DEATH_OVERS);
        assertTrue(atTheDeath.runs() < usual.runs(), "death bowler " + atTheDeath + ", usual " + usual);
        assertEquals(bowlInPhase(SEAMER, batter, InningsPhase.MIDDLE_OVERS),
                bowlInPhase(death, batter, InningsPhase.MIDDLE_OVERS));
    }

    @Test
    void composedBattersGetOutLessUnderPressure() {
        Player steady = Players.named("Steady").batting(70).bowling(5).composure(90).build();
        Player jittery = Players.named("Jittery").batting(70).bowling(5).composure(50).build();
        Pressure dots = new Pressure(10, 0);
        assertTrue(bowlUnder(SEAMER, steady, dots).wickets() < bowlUnder(SEAMER, jittery, dots).wickets());
        Player unrated = Players.named("Unrated").batting(70).bowling(5).build();
        assertEquals(bowlUnder(SEAMER, unrated, dots),
                bowlUnder(SEAMER, Players.named("Unrated").batting(70).bowling(5).composure(70).build(), dots));
    }

    @Test
    void aStrongArmedSideConcedesFewerTwosAndRunsMoreOut() {
        Player batter = batter(70, 70, 70, 70);
        int[] usual = runsByKind(SEAMER, batter, 0);
        int[] strong = runsByKind(SEAMER, batter, 10);
        assertTrue(strong[2] < usual[2], "twos: strong arms " + strong[2] + ", usual " + usual[2]);
        assertTrue(strong[1] > usual[1], "singles: strong arms " + strong[1] + ", usual " + usual[1]);
    }

    /**
     * @return how many balls went for each number of runs, from 0 to 6
     */
    private static int[] runsByKind(Player bowler, Player batter, double arm) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int[] kinds = new int[7];
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(Delivery.of(bowler, batter, MatchType.FIFTY_OVER)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET).withArm(arm));
            if (!ball.wicket() && ball.extra() == null) {
                kinds[Math.min(6, ball.runs())]++;
            }
        }
        return kinds;
    }

    private static Totals bowlInPhase(Player bowler, Player batter, InningsPhase phase) {
        return bowlWith(bowler, batter, d -> d.withPhase(phase), MatchType.TWENTY_OVER);
    }

    private static Totals bowlUnder(Player bowler, Player batter, Pressure pressure) {
        return bowlWith(bowler, batter, d -> d.withPressure(pressure), MatchType.FIFTY_OVER);
    }

    private static Totals bowlWith(Player bowler, Player batter, java.util.function.UnaryOperator<Delivery> change,
                                   MatchType matchType) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        int boundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(change.apply(Delivery.of(bowler, batter, matchType)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET)));
            runs += ball.runs();
            if (ball.runs() >= 4) boundaries++;
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs, boundaries);
    }

    @Test
    void accurateBowlersAreHarderToScoreOff() {
        Player batter = batter(70, 70, 70, 70);
        Totals accurate = bowl(seamer(90, 70), batter, MatchType.FIFTY_OVER);
        Totals average = bowl(SEAMER, batter, MatchType.FIFTY_OVER);
        Totals wayward = bowl(seamer(50, 70), batter, MatchType.FIFTY_OVER);
        assertTrue(accurate.runs() < average.runs() && average.runs() < wayward.runs(),
                "accurate " + accurate + ", average " + average + ", wayward " + wayward);
        assertTrue(accurate.boundaries() < wayward.boundaries(), "accurate " + accurate + ", wayward " + wayward);
    }

    @Test
    void accuracyOnlyShiftsTheScoringEdgeWithANeutralLanding() {
        PitchSpot spot = PitchSpot.forBatter(7, 25, BattingHand.RIGHT);
        Landing pitched = new Landing.Pitched(
                new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE), PitchAttributes.MIDWAY);
        BowlingAttributes accurate = seamer(90, 70).bowlingAttributes();
        assertEquals(20 * AttributeBasedBallCalculator.ACCURACY_WEIGHT,
                AttributeBasedBallCalculator.accuracyEdge(accurate, Landing.NEUTRAL), 1e-9);
        assertEquals(-20 * AttributeBasedBallCalculator.ACCURACY_WEIGHT,
                AttributeBasedBallCalculator.accuracyEdge(seamer(50, 70).bowlingAttributes(), Landing.NEUTRAL), 1e-9);
        assertEquals(0, AttributeBasedBallCalculator.accuracyEdge(accurate, pitched));
    }

    /**
     * With every ball landed, accuracy counts only through how close to the target the ball lands, which is still
     * enough to make an accurate bowler harder to score off.
     */
    @Test
    void accurateBowlersAreHarderToScoreOffWhenEveryBallIsLanded() {
        Player batter = batter(70, 70, 70, 70);
        Totals accurate = bowlLanded(seamer(95, 70), batter);
        Totals wayward = bowlLanded(seamer(30, 70), batter);
        assertTrue(accurate.runs() < wayward.runs() * 0.97, "accurate " + accurate + ", wayward " + wayward);
    }

    private static Totals bowlLanded(Player bowler, Player batter) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        Delivering delivering = Delivering.seeded(new Random(42));
        BowlingSituation situation = BowlingSituation.of(bowler, batter);
        BowlingPlan plan = TargetChooser.choose(situation);
        int wickets = 0;
        int runs = 0;
        int boundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            Trajectory trajectory = delivering.bowl(situation, plan, _ -> PitchAttributes.MIDWAY);
            BallResult ball = calculator.calculateBall(Delivery.of(bowler, batter, MatchType.FIFTY_OVER)
                    .withLanding(new Landing.Pitched(trajectory, PitchAttributes.MIDWAY)));
            runs += ball.runs();
            if (ball.runs() >= 4) boundaries++;
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs, boundaries);
    }

    @Test
    void bowlersWhoMoveTheBallTakeMoreWickets() {
        Player batter = batter(70, 70, 70, 70);
        Totals swinger = bowl(seamer(70, 90), batter, MatchType.TEST);
        Totals average = bowl(SEAMER, batter, MatchType.TEST);
        Totals straight = bowl(seamer(70, 50), batter, MatchType.TEST);
        assertTrue(swinger.wickets() > average.wickets() && average.wickets() > straight.wickets(),
                "swinger " + swinger + ", average " + average + ", straight " + straight);
    }

    @Test
    void movementScalesWhatTheConditionsAreWorth() {
        assertEquals(1, AttributeBasedBallCalculator.movementFactor(seamer(40, 70).bowlingAttributes()));
        assertEquals(1.5, AttributeBasedBallCalculator.movementFactor(seamer(70, 95).bowlingAttributes()), 1e-9);
        assertEquals(0.5, AttributeBasedBallCalculator.movementFactor(seamer(70, 45).bowlingAttributes()), 1e-9);
        assertEquals(2, AttributeBasedBallCalculator.movementFactor(new BowlingAttributes(40, BowlingArm.LEFT,
                BowlingStyle.FAST, 90, 40, 100)), 1e-9, "never more than double");
        assertEquals(0, AttributeBasedBallCalculator.movementFactor(seamer(70, 0).bowlingAttributes()),
                "never less than nothing");
    }

    @Test
    void aSeamerWhoDoesntMoveTheBallGetsNothingFromTheNewBallTheSkyOrTheSeam() {
        Player batter = batter(70, 70, 70, 70);
        Player straight = seamer(70, 20);
        assertEquals(bowlWithBall(straight, batter, NEUTRAL_BALL), bowlWithBall(straight, batter, 0));
        assertEquals(bowlIn(straight, batter, Weather.NEUTRAL),
                bowlIn(straight, batter, new Weather(Weather.Sky.OVERCAST, false)));
        PitchAttributes seaming = new PitchAttributes(90, PitchAttributes.MIDWAY.unevenBounce(),
                PitchAttributes.MIDWAY.spin());
        assertEquals(bowl(straight, batter, PitchAttributes.MIDWAY), bowl(straight, batter, seaming));
    }

    @Test
    void aSpinnerWhoDoesntTurnTheBallGetsNothingFromATurningPitch() {
        Player batter = batter(70, 70, 70, 70);
        PitchAttributes turning = new PitchAttributes(PitchAttributes.MIDWAY.seamMovement(),
                PitchAttributes.MIDWAY.unevenBounce(), 90);
        assertEquals(bowl(spinner(20), batter, PitchAttributes.MIDWAY), bowl(spinner(20), batter, turning));
    }

    @Test
    void bowlersWhoMoveTheBallMakeMoreOfHelpfulConditions() {
        Player batter = batter(70, 70, 70, 70);
        Weather overcast = new Weather(Weather.Sky.OVERCAST, false);
        int swingerGain = bowlIn(seamer(70, 95), batter, overcast).wickets()
                - bowlIn(seamer(70, 95), batter, Weather.NEUTRAL).wickets();
        int averageGain = bowlIn(SEAMER, batter, overcast).wickets() - bowlIn(SEAMER, batter, Weather.NEUTRAL).wickets();
        assertTrue(swingerGain > averageGain, "swinger gains " + swingerGain + ", average " + averageGain);

        assertEquals(1.5 * AttributeBasedBallCalculator.OVERCAST_RATING,
                AttributeBasedBallCalculator.weatherRating(seamer(70, 95).bowlingAttributes(), overcast), 1e-9);
        assertEquals(AttributeBasedBallCalculator.DEW_SEAM_RATING,
                AttributeBasedBallCalculator.weatherRating(seamer(70, 20).bowlingAttributes(),
                        new Weather(Weather.Sky.OVERCAST, true)), 1e-9, "dew takes away everyone's grip alike");
    }

    private static Player traits(int running, int power, int shortBall) {
        return Players.named("Batter")
                .batting(70).running(running).power(power).shortBall(shortBall).bowling(5).build();
    }

    private static Player quick(BowlingStyle style, int speed) {
        return Players.named("Quick").batting(10).bowling(70, BowlingArm.RIGHT, style, speed).build();
    }

    @Test
    void onlyQuickSeamersTestABatterAgainstTheShortBall() {
        BattingAttributes weak = traits(70, 70, 50).battingAttributes();
        assertEquals(0, AttributeBasedBallCalculator.shortBallEdge(weak, quick(BowlingStyle.FAST_MEDIUM, 75).bowlingAttributes()), 0);
        assertEquals(-10, AttributeBasedBallCalculator.shortBallEdge(weak, quick(BowlingStyle.FAST, 90).bowlingAttributes()));
        assertEquals(-10, AttributeBasedBallCalculator.shortBallEdge(weak, quick(BowlingStyle.FAST, 95).bowlingAttributes()));
        assertEquals(-4, AttributeBasedBallCalculator.shortBallEdge(weak, quick(BowlingStyle.FAST_MEDIUM, 81).bowlingAttributes()), 1e-9);
        assertEquals(0, AttributeBasedBallCalculator.shortBallEdge(weak, quick(BowlingStyle.MEDIUM, 70).bowlingAttributes()), 0);
        assertEquals(0, AttributeBasedBallCalculator.shortBallEdge(weak, quick(BowlingStyle.WRIST_SPIN, 90).bowlingAttributes()));
    }

    @Test
    void battersWeakAgainstTheShortBallStruggleAgainstPace() {
        Player fast = quick(BowlingStyle.FAST, 90);
        Totals weak = bowl(fast, traits(70, 70, 30), MatchType.TEST);
        Totals strong = bowl(fast, traits(70, 70, 100), MatchType.TEST);
        assertTrue(weak.wickets() > strong.wickets() && weak.runs() < strong.runs(),
                "weak " + weak + ", strong " + strong);
    }

    @Test
    void powerHittersHitMoreBoundariesForAboutTheSameRuns() {
        for (MatchType matchType : MatchType.values()) {
            Totals hitter = bowl(SEAMER, traits(70, 95, 70), matchType);
            Totals nudger = bowl(SEAMER, traits(70, 45, 70), matchType);
            assertTrue(hitter.boundaries() > nudger.boundaries(), "hitter " + hitter + ", nudger " + nudger);
            assertEquals(nudger.runs(), hitter.runs(), nudger.runs() * 0.04, matchType.toString());
        }
    }

    @Test
    void goodRunnersScoreMoreAndGetOutLess() {
        Totals quick = bowl(SEAMER, traits(100, 70, 70), MatchType.TWENTY_OVER);
        Totals slow = bowl(SEAMER, traits(35, 70, 70), MatchType.TWENTY_OVER);
        assertTrue(quick.runs() > slow.runs() && quick.wickets() < slow.wickets(), "quick " + quick + ", slow " + slow);
    }

    @Test
    void aGoodRunnerAtTheOtherEndHelpsTheStriker() {
        Player striker = traits(70, 70, 70);
        Totals quick = bowlRunningWith(striker, traits(100, 70, 70));
        Totals slow = bowlRunningWith(striker, traits(35, 70, 70));
        assertTrue(quick.runs() > slow.runs() && quick.wickets() < slow.wickets(), "quick " + quick + ", slow " + slow);
    }

    @Test
    void aPartnerWhoRunsLikeTheStrikerPlaysAsThoughOnlyTheStrikerCounted() {
        Player striker = traits(90, 70, 70);
        assertEquals(bowl(SEAMER, striker, MatchType.TWENTY_OVER), bowlRunningWith(striker, striker));
    }

    private static Totals bowlRunningWith(Player striker, Player nonStriker) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        Delivery delivery = Delivery.of(SEAMER, striker, MatchType.TWENTY_OVER)
                .withBallsFaced(Temperament.BALLS_TO_GET_SET).withNonStriker(nonStriker);
        int wickets = 0;
        int runs = 0;
        int boundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(delivery);
            runs += ball.runs();
            if (ball.runs() >= 4) boundaries++;
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs, boundaries);
    }

    @Test
    void aBatterFarmingTheStrikeTurnsDownSinglesEarlyInTheOver() {
        Player batter = batter(70, 70, 70, 70);
        int[] usual = runsByKind(SEAMER, batter, d -> d);
        int[] refusing = runsByKind(SEAMER, batter, d -> d.withFarming(Farming.REFUSE_SINGLES));
        assertEquals(0, refusing[1]);
        assertEquals(usual[0] + usual[1], refusing[0], "each single becomes a dot");
        assertEquals(usual[4], refusing[4], "the same numbers are drawn");
    }

    @Test
    void aBatterFarmingTheStrikeLooksForOneAtTheEndOfTheOver() {
        Player batter = batter(70, 70, 70, 70);
        int[] usual = runsByKind(SEAMER, batter, d -> d);
        int[] looking = runsByKind(SEAMER, batter, d -> d.withFarming(Farming.LOOK_FOR_ONE));
        assertTrue(looking[1] > usual[1] * 1.2, "singles: looking " + looking[1] + ", usual " + usual[1]);
        assertTrue(looking[0] < usual[0], "dots: looking " + looking[0] + ", usual " + usual[0]);
    }

    @Test
    void aRatedBatterGetsOutMoreOftenInACollapse() {
        Player batter = batter(75, 65, 70, 70);
        Totals steady = bowlUnder(SEAMER, batter, new Pressure(0, 3, 0, 1));
        Totals collapsing = bowlUnder(SEAMER, batter, new Pressure(0, 3, 0, 3));
        assertTrue(collapsing.wickets() > steady.wickets(), "collapsing " + collapsing + ", steady " + steady);
    }

    private static int[] runsByKind(Player bowler, Player batter, java.util.function.UnaryOperator<Delivery> change) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int[] kinds = new int[7];
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(change.apply(Delivery.of(bowler, batter, MatchType.FIFTY_OVER)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET)));
            if (!ball.wicket() && ball.extra() == null) {
                kinds[Math.min(6, ball.runs())]++;
            }
        }
        return kinds;
    }

    @Test
    void aBatterOutOfFormGetsOutMoreOftenWhileGettingSet() {
        Player batter = batter(70, 70, 70, 70);
        Totals inForm = bowlWith(SEAMER, batter, d -> d.withBallsFaced(0).withConfidence(new Confidence(1, 0)),
                MatchType.FIFTY_OVER);
        Totals outOfForm = bowlWith(SEAMER, batter, d -> d.withBallsFaced(0).withConfidence(new Confidence(-1, 0)),
                MatchType.FIFTY_OVER);
        assertTrue(outOfForm.wickets() > inForm.wickets() * 1.3, "out of form " + outOfForm + ", in form " + inForm);
    }

    @Test
    void aBatterLiftedByTheirCaptainGetsOutLessAndABowlerLiftedByTheirsTakesMoreWickets() {
        Player batter = batter(70, 70, 70, 70);
        Totals lifted = bowlWith(SEAMER, batter, d -> d.withLeadership(new Leadership(4, 0)), MatchType.FIFTY_OVER);
        Totals none = bowlWith(SEAMER, batter, d -> d, MatchType.FIFTY_OVER);
        Totals bowledFor = bowlWith(SEAMER, batter, d -> d.withLeadership(new Leadership(0, 4)),
                MatchType.FIFTY_OVER);
        assertTrue(lifted.wickets() < none.wickets() && none.wickets() < bowledFor.wickets(),
                "lifted " + lifted + ", none " + none + ", bowled for " + bowledFor);
    }

    @Test
    void noCaptainsChangeNothing() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowlWith(SEAMER, batter, d -> d, MatchType.TWENTY_OVER),
                bowlWith(SEAMER, batter, d -> d.withLeadership(new Leadership(0, 0)), MatchType.TWENTY_OVER));
    }

    @Test
    void aBatterInTheirPlaceGetsOutLessThanOneOutOfIt() {
        Player batter = batter(70, 70, 70, 70);
        Totals inPlace = bowlWith(SEAMER, batter, d -> d.withRoleFit(1), MatchType.FIFTY_OVER);
        Totals none = bowlWith(SEAMER, batter, d -> d, MatchType.FIFTY_OVER);
        Totals outOfPlace = bowlWith(SEAMER, batter, d -> d.withRoleFit(-4.5), MatchType.FIFTY_OVER);
        assertTrue(inPlace.wickets() < none.wickets() && none.wickets() < outOfPlace.wickets(),
                "in place " + inPlace + ", none " + none + ", out of place " + outOfPlace);
    }

    @Test
    void aBatterWhoDoesNotMindWhereTheyBatPlaysAsBefore() {
        Player batter = batter(70, 70, 70, 70);
        assertEquals(bowlWith(SEAMER, batter, d -> d, MatchType.TEST),
                bowlWith(SEAMER, batter, d -> d.withRoleFit(0), MatchType.TEST));
    }
}
