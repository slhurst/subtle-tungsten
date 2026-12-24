package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.Breeze;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliveringTest {

    private static final int BALLS = 20_000;

    private static final Player BATTER = Players.named("Batter").batting(60).bowling(10).build();

    private static Player bowler(BowlingArm arm, BowlingStyle style, int accuracy) {
        return Players.named("Bowler").batting(20).bowling(70, arm, style).accuracy(accuracy).movement(80).build();
    }

    private static List<Trajectory> bowl(BowlingSituation situation, PitchAttributes surface) {
        Delivering delivering = Delivering.seeded(new Random(1));
        BowlingPlan plan = TargetChooser.choose(situation);
        return Stream.generate(() -> delivering.bowl(situation, plan, _ -> surface)).limit(BALLS).toList();
    }

    private static double share(List<Trajectory> balls, Predicate<Trajectory> test) {
        return (double) balls.stream().filter(test).count() / balls.size();
    }

    private static double onTarget(BowlingSituation situation) {
        return onTarget(situation, TargetChooser.choose(situation));
    }

    private static double onTarget(BowlingSituation situation, BowlingPlan plan) {
        Delivering delivering = Delivering.seeded(new Random(1));
        int speed = situation.bowler().speedInMph();
        BattingHand hand = BattingHand.RIGHT;
        return share(Stream.generate(() -> delivering.bowl(situation, plan, _ -> PitchAttributes.MIDWAY))
                        .limit(BALLS).toList(),
                t -> Length.of(t.landed(), speed) == Length.of(t.target(), speed)
                        && Line.of(t.landed(), hand) == Line.of(t.target(), hand));
    }

    @Test
    void accuracyDecidesHowOftenTheTargetIsHit() {
        for (BowlingStyle style : List.of(BowlingStyle.FAST, BowlingStyle.WRIST_SPIN)) {
            assertEquals(0.6, onTarget(BowlingSituation.of(bowler(BowlingArm.RIGHT, style, 50), BATTER)), 0.015);
            assertEquals(0.8, onTarget(BowlingSituation.of(bowler(BowlingArm.RIGHT, style, 90), BATTER)), 0.015);
        }
    }

    @Test
    void swingDoesNotChangeHowOftenTheTargetIsHit() {
        BowlingSituation swinging = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 50), BATTER)
                .withBallAge(0).withWeather(new Weather(Weather.Sky.OVERCAST, false));
        // The new ball is pitched up, and a full length is twice as long as a good one, so it's hit more often than a
        // good length
        BowlingPlan full = TargetChooser.choose(swinging);
        BowlingSituation still = BowlingSituation.of(swinging.bowler(), BATTER);
        assertEquals(onTarget(still, full), onTarget(swinging, full), 0.015);
    }

    @Test
    void formAndFatigueChangeAccuracyOnTheDay() {
        Player bowler = bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 50);
        assertEquals(0.55, onTarget(BowlingSituation.of(bowler, BATTER).withFatigue(10)), 0.015);
        assertEquals(0.65, onTarget(BowlingSituation.of(bowler.withForm(10), BATTER)), 0.015);
    }

    @Test
    void fullBallsScatterNoMoreInLengthThanGoodOnes() {
        BowlingSituation good = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 70), BATTER);
        BowlingSituation full = good.withBallAge(0).withWeather(new Weather(Weather.Sky.OVERCAST, false));
        assertEquals(lengthSpread(good), lengthSpread(full), 0.02);
    }

    private static double lengthSpread(BowlingSituation situation) {
        return Math.sqrt(bowl(situation, PitchAttributes.MIDWAY).stream()
                .mapToDouble(t -> Math.pow(t.landed().fromStumpsM() - t.target().fromStumpsM(), 2))
                .average().orElseThrow());
    }

    private static double meanSwing(BowlingArm arm, BowlingStyle style, int ballAge, Weather weather) {
        BowlingSituation situation = BowlingSituation.of(bowler(arm, style, 70), BATTER).withBallAge(ballAge)
                .withWeather(weather);
        return bowl(situation, PitchAttributes.MIDWAY).stream().mapToDouble(Trajectory::swingCm).average()
                .orElseThrow();
    }

    @Test
    void swingDependsOnArmBallAndSky() {
        double newBall = meanSwing(BowlingArm.RIGHT, BowlingStyle.FAST, 0, Weather.NEUTRAL);
        assertTrue(newBall < 0);
        assertTrue(meanSwing(BowlingArm.LEFT, BowlingStyle.FAST, 0, Weather.NEUTRAL) > 0);
        assertTrue(meanSwing(BowlingArm.RIGHT, BowlingStyle.FAST, 0,
                new Weather(Weather.Sky.OVERCAST, false)) < newBall);
        assertTrue(meanSwing(BowlingArm.RIGHT, BowlingStyle.FAST, 0,
                new Weather(Weather.Sky.CLEAR, false)) > newBall);
        assertTrue(meanSwing(BowlingArm.RIGHT, BowlingStyle.FAST, 0,
                new Weather(Weather.Sky.CLOUDY, true)) > newBall);
        // An old ball reverses for the quicker bowlers only
        assertTrue(meanSwing(BowlingArm.RIGHT, BowlingStyle.FAST, 60, Weather.NEUTRAL) > 0);
        assertTrue(meanSwing(BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM, 60, Weather.NEUTRAL) > 0);
        assertEquals(0, meanSwing(BowlingArm.RIGHT, BowlingStyle.MEDIUM, 60, Weather.NEUTRAL));
        assertEquals(0, meanSwing(BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN, 0, Weather.NEUTRAL));
    }

    private static double meanTurn(BowlingArm arm, BattingHand hand, PitchAttributes surface) {
        Player batter = Players.named("Batter").batting(60, hand).bowling(10).build();
        return bowl(BowlingSituation.of(bowler(arm, BowlingStyle.FINGER_SPIN, 70), batter), surface).stream()
                .mapToDouble(Trajectory::deviationCm).average().orElseThrow();
    }

    @Test
    void spinTurnsTheStockWayAndMoreOnAWornPitch() {
        // An off break moves towards the bowler's right, and a slow left-armer's stock ball towards their left
        double worn = meanTurn(BowlingArm.RIGHT, BattingHand.RIGHT, PitchAttributes.WORN);
        assertTrue(worn > meanTurn(BowlingArm.RIGHT, BattingHand.RIGHT, PitchAttributes.FRESH));
        assertTrue(meanTurn(BowlingArm.RIGHT, BattingHand.LEFT, PitchAttributes.WORN) > 0);
        assertTrue(meanTurn(BowlingArm.LEFT, BattingHand.RIGHT, PitchAttributes.WORN) < 0);
        assertTrue(meanTurn(BowlingArm.LEFT, BattingHand.LEFT, PitchAttributes.WORN) < 0);
    }

    private static List<Trajectory> bowl(BowlingSituation situation, BowlingPlan plan, PitchAttributes surface) {
        Delivering delivering = Delivering.seeded(new Random(1));
        return Stream.generate(() -> delivering.bowl(situation, plan, _ -> surface)).limit(BALLS).toList();
    }

    @Test
    void theOneThatComesBackSwingsTheOtherWay() {
        BowlingSituation situation = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 70), BATTER)
                .withBallAge(0);
        BowlingPlan stock = TargetChooser.choose(situation);
        BowlingPlan back = new BowlingPlan(stock.angle(), stock.target(), SetUp.Kind.THE_OTHER_WAY);

        double away = bowl(situation, stock, PitchAttributes.MIDWAY).stream().mapToDouble(Trajectory::swingCm)
                .average().orElseThrow();
        double comingBack = bowl(situation, back, PitchAttributes.MIDWAY).stream().mapToDouble(Trajectory::swingCm)
                .average().orElseThrow();

        assertTrue(away < 0);
        assertEquals(-away, comingBack, 0.01);
    }

    @Test
    void theOneThatGoesStraightOnHardlyTurns() {
        BowlingSituation situation = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN, 70),
                BATTER);
        BowlingPlan stock = TargetChooser.choose(situation);
        BowlingPlan straight = new BowlingPlan(stock.angle(), stock.target(), SetUp.Kind.STRAIGHT_ON);

        double turn = bowl(situation, stock, PitchAttributes.WORN).stream().mapToDouble(Trajectory::deviationCm)
                .average().orElseThrow();
        double skid = bowl(situation, straight, PitchAttributes.WORN).stream().mapToDouble(Trajectory::deviationCm)
                .average().orElseThrow();

        assertEquals(turn * Delivering.STRAIGHT_ON_TURN, skid, 0.01);
    }

    @Test
    void bowlingWideOfTheCreaseCostsAccuracy() {
        BowlingSituation situation = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 70), BATTER);
        BowlingPlan close = TargetChooser.choose(situation);
        BowlingPlan wide = new BowlingPlan(Angle.WIDE_OVER_THE_WICKET, close.target());

        assertTrue(onTarget(situation, wide) < onTarget(situation, close) - 0.03);
    }

    @Test
    void bounceIsTrueUnlessThePitchIsUneven() {
        BowlingSituation situation = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 70), BATTER);
        assertEquals(1, share(bowl(situation, new PitchAttributes(50, 0, 50)), t -> t.bounce() == Bounce.TRUE));
        List<Trajectory> uneven = bowl(situation, new PitchAttributes(50, 100, 50));
        assertEquals(0.15, share(uneven, t -> t.bounce() == Bounce.KEPT_LOW), 0.01);
        assertEquals(0.15, share(uneven, t -> t.bounce() == Bounce.STEEP), 0.01);
    }

    @Test
    void unseededBowlsABall() {
        BowlingSituation situation = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 70), BATTER);
        assertNotNull(Delivering.unseeded()
                .bowl(situation, TargetChooser.choose(situation), _ -> PitchAttributes.MIDWAY));
    }

    @Test
    void aPatchMakesItsBounceMoreLikely() {
        BowlingSituation situation = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 70), BATTER);
        Delivering delivering = Delivering.seeded(new Random(1));
        TrajectoryModel.Surface patch = new TrajectoryModel.Surface() {
            @Override
            public PitchAttributes at(PitchSpot spot) {
                return new PitchAttributes(50, 0, 50);
            }

            @Override
            public Bounce bounceBias(PitchSpot spot) {
                return Bounce.STEEP;
            }
        };
        List<Trajectory> balls = Stream
                .generate(() -> delivering.bowl(situation, TargetChooser.choose(situation), patch))
                .limit(BALLS).toList();

        assertEquals(Delivering.PATCH_CHANCE, share(balls, t -> t.bounce() == Bounce.STEEP), 0.01);
        assertEquals(0, share(balls, t -> t.bounce() == Bounce.KEPT_LOW));
    }

    @Test
    void bowlersOfDifferentAccuracyBowlingInTurnEachBowlAsTheyWouldAlone() {
        // The spread of a bowler's accuracy is kept from one ball to the next, which mustn't hand it to another bowler
        List<BowlingSituation> situations = List.of(
                BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 90), BATTER),
                BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 30), BATTER),
                BowlingSituation.of(bowler(BowlingArm.LEFT, BowlingStyle.FINGER_SPIN, 60), BATTER));
        Random kept = new Random(7);
        Random afresh = new Random(7);
        Delivering delivering = Delivering.seeded(kept);

        for (int ball = 0; ball < 60; ball++) {
            // Two balls a bowler, so that a spread is used again as well as replaced
            BowlingSituation situation = situations.get(ball / 2 % situations.size());
            BowlingPlan plan = TargetChooser.choose(situation);

            // The same draws through a Delivering that has kept nothing
            assertEquals(Delivering.seeded(afresh).bowl(situation, plan, _ -> PitchAttributes.MIDWAY),
                    delivering.bowl(situation, plan, _ -> PitchAttributes.MIDWAY), "ball " + ball);
        }
    }

    private static double averageSwing(Breeze breeze) {
        BowlingSituation situation = BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.FAST, 70), BATTER)
                .withBallAge(0).withBreeze(breeze);
        return bowl(situation, PitchAttributes.MIDWAY).stream().mapToDouble(Trajectory::swingCm).average()
                .orElseThrow();
    }

    @Test
    void aBreezeAcrossThePitchHelpsTheBallSwingOrHoldsItUp() {
        // A right-armer swings it to their left, which is negative
        double still = averageSwing(Breeze.NONE);
        assertTrue(averageSwing(new Breeze(0, -15)) < still * 1.2, "with the swing");
        assertTrue(averageSwing(new Breeze(0, 15)) > still * 0.8, "against it");
    }
}
