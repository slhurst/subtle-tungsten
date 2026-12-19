package org.merrihurst.subtletungsten.engine.ball;

import java.util.Random;
import org.merrihurst.subtletungsten.engine.TargetChooser;
import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.BowlingSituation;
import org.merrihurst.subtletungsten.engine.BowlingPlan;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LandingEffectTest {

    private static final Player SEAMER = Players.named("Seamer").batting(10)
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM).build();
    private static final Player SPINNER = Players.named("Spinner").batting(10)
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).build();
    private static final Player BATTER = Players.named("Batter").batting(70).bowling(5).build();

    /* Distances from the stumps, and towards a right-hander's off side, that give each length and line at pace. */
    private static final double FULL_TOSS = -0.5;
    private static final double YORKER = 1;
    private static final double FULL = 4;
    private static final double GOOD = 7;
    private static final double BACK = 9;
    private static final double SHORT = 12;
    private static final double DOWN_LEG = -70;
    private static final double LEG = -25;
    private static final double STUMPS = 0;
    private static final double CHANNEL = 25;
    private static final double WIDE = 70;

    private static Landing.Pitched landing(double fromStumps, double offside, double deviation, Bounce bounce,
                                           PitchAttributes surface) {
        PitchSpot spot = PitchSpot.forBatter(fromStumps, offside, BattingHand.RIGHT);
        return new Landing.Pitched(new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, deviation, bounce), surface);
    }

    private static LandingEffect effect(Player bowler, double fromStumps, double offside, double deviation,
                                        Bounce bounce, PitchAttributes surface) {
        return effect(MatchType.TEST, fromStumps, offside, deviation, bowler, bounce, surface);
    }

    private static LandingEffect effect(MatchType matchType, double fromStumps, double offside, double deviation,
                                        Player bowler, Bounce bounce, PitchAttributes surface) {
        return LandingEffect.of(Delivery.of(bowler, BATTER, matchType)
                .withLanding(landing(fromStumps, offside, deviation, bounce, surface)));
    }

    /**
     * @param offsideMovement how far the ball moves off the pitch towards the right-handed batter's off side
     */
    private static ExtraOdds.Wide wide(MatchType matchType, double fromStumps, double offside, double offsideMovement) {
        // Lines are measured towards the bowler's right, which is a right-hander's leg side
        return effect(matchType, fromStumps, offside, -offsideMovement, SEAMER, Bounce.TRUE, PitchAttributes.MIDWAY)
                .wide();
    }

    private static LandingEffect seam(double fromStumps, double offside) {
        return effect(SEAMER, fromStumps, offside, LandingEffect.TYPICAL_SEAM_DEVIATION_CM, Bounce.TRUE,
                PitchAttributes.MIDWAY);
    }

    @Test
    void aNeutralLandingChangesNothing() {
        LandingEffect neutral = LandingEffect.of(Delivery.of(SEAMER, BATTER, MatchType.TEST)
                .withPitch(PitchAttributes.WORN));
        assertEquals(new LandingEffect(PitchAttributes.WORN, 0, 0, 1, ExtraOdds.Wide.DRAWN, 1, 1, 1, false), neutral);
    }

    /**
     * Over what {@link Delivering} really gives an average bowler, rather than a tidy spread of lengths and lines. The
     * simulator's detailed mode is the finer check.
     */
    @Test
    void anAverageSpreadAboutCancelsOut() {
        Player bowler = Players.named("Average").batting(20).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST).build();
        BowlingSituation situation = BowlingSituation.of(bowler, BATTER);
        BowlingPlan plan = TargetChooser.choose(situation);
        Delivering delivering = Delivering.seeded(new Random(1));
        int balls = 20_000;
        double survival = 0;
        double scoring = 0;
        double boundaries = 0;
        double bowled = 0;
        for (int i = 0; i < balls; i++) {
            Trajectory trajectory = delivering.bowl(situation, plan, _ -> PitchAttributes.MIDWAY);
            LandingEffect effect = LandingEffect.of(Delivery.of(bowler, BATTER, MatchType.TEST)
                    .withLanding(new Landing.Pitched(trajectory, PitchAttributes.MIDWAY)));
            survival += effect.survivalEdge() / balls;
            scoring += effect.scoringEdge() / balls;
            boundaries += effect.boundaryFactor() / balls;
            bowled += effect.bowledFactor() / balls;
        }
        assertEquals(0, survival, 1.5);
        assertEquals(0, scoring, 2);
        assertEquals(1, boundaries, 0.05);
        assertEquals(1, bowled, 0.05);
    }

    @Test
    void lengthAndLineShiftTheEdges() {
        assertTrue(seam(FULL, STUMPS).survivalEdge() < seam(GOOD, CHANNEL).survivalEdge());
        assertTrue(seam(SHORT, WIDE).survivalEdge() > seam(GOOD, CHANNEL).survivalEdge());
        assertTrue(seam(SHORT, WIDE).scoringEdge() > seam(GOOD, CHANNEL).scoringEdge());
        assertTrue(seam(YORKER, STUMPS).bowledFactor() > seam(SHORT, STUMPS).bowledFactor());
        assertTrue(seam(FULL_TOSS, STUMPS).boundaryFactor() > 1);
    }

    @Test
    void aBallIsWideOnlyWhenItPassesTheBatterBeyondTheFormatsLine() {
        assertEquals(ExtraOdds.Wide.NOT_CALLED, wide(MatchType.TWENTY_OVER, GOOD, CHANNEL, 0));
        assertEquals(ExtraOdds.Wide.CALLED, wide(MatchType.TWENTY_OVER, GOOD, WIDE, 0));
        assertEquals(ExtraOdds.Wide.CALLED, wide(MatchType.FIFTY_OVER, GOOD, DOWN_LEG, 0));
        // Test umpires want a ball out of the batter's reach
        assertEquals(ExtraOdds.Wide.NOT_CALLED, wide(MatchType.TEST, GOOD, WIDE, 0));
        assertEquals(ExtraOdds.Wide.CALLED, wide(MatchType.TEST, GOOD, WIDE + 20, 0));
        assertEquals(ExtraOdds.Wide.NOT_CALLED, wide(MatchType.TEST, GOOD, -40, 0));
    }

    /** With nothing drawn for wides, accuracy has only how far a bowler's line strays to make a difference through. */
    @Test
    void anInaccurateBowlerBowlsMoreWides() {
        int wayward = wides(30);
        int accurate = wides(95);
        assertTrue(wayward > 2 * accurate, wayward + " wides against " + accurate);
    }

    private static int wides(int accuracy) {
        Player bowler = Players.named("Bowler").batting(20)
                .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM, 85).accuracy(accuracy).build();
        BowlingSituation situation = BowlingSituation.of(bowler, BATTER);
        BowlingPlan plan = TargetChooser.choose(situation);
        Delivering delivering = Delivering.seeded(new Random(3));
        int wides = 0;
        for (int i = 0; i < 20_000; i++) {
            Trajectory trajectory = delivering.bowl(situation, plan, _ -> PitchAttributes.MIDWAY);
            LandingEffect effect = LandingEffect.of(Delivery.of(bowler, BATTER, MatchType.TWENTY_OVER)
                    .withLanding(new Landing.Pitched(trajectory, PitchAttributes.MIDWAY)));
            if (effect.wide() == ExtraOdds.Wide.CALLED) {
                wides++;
            }
        }
        return wides;
    }

    @Test
    void aWideIsJudgedAfterTheBallHasMovedOffThePitch() {
        assertEquals(ExtraOdds.Wide.CALLED, wide(MatchType.TWENTY_OVER, GOOD, 40, 10));
        assertEquals(ExtraOdds.Wide.NOT_CALLED, wide(MatchType.TWENTY_OVER, GOOD, 50, -10));
        // A full toss never touches the pitch, so only where it was bowled counts
        assertEquals(ExtraOdds.Wide.NOT_CALLED, wide(MatchType.TWENTY_OVER, FULL_TOSS, 40, 10));
    }

    @Test
    void nobodyIsLbwToABallPitchedOutsideLeg() {
        assertEquals(0, seam(GOOD, LEG).lbwFactor());
        assertEquals(0, seam(GOOD, DOWN_LEG).lbwFactor());
        assertTrue(seam(FULL_TOSS, LEG).lbwFactor() > 0);
    }

    @Test
    void theAngleChangesTheChanceOfAnLbw() {
        // Over the wicket, a right-armer comes in at a right-hander and goes across a left-hander
        assertEquals(1, LandingEffect.lbwByAngle(Angle.OVER_THE_WICKET, BowlingArm.RIGHT, BattingHand.RIGHT));
        assertEquals(LandingEffect.ACROSS_LBW,
                LandingEffect.lbwByAngle(Angle.OVER_THE_WICKET, BowlingArm.RIGHT, BattingHand.LEFT));
        assertEquals(LandingEffect.WIDE_IN_LBW,
                LandingEffect.lbwByAngle(Angle.WIDE_ROUND_THE_WICKET, BowlingArm.RIGHT, BattingHand.LEFT));
        assertEquals(LandingEffect.WIDE_ACROSS_LBW,
                LandingEffect.lbwByAngle(Angle.WIDE_OVER_THE_WICKET, BowlingArm.LEFT, BattingHand.RIGHT));
        assertTrue(LandingEffect.WIDE_ACROSS_LBW < LandingEffect.ACROSS_LBW && LandingEffect.WIDE_IN_LBW > 1);

        PitchSpot spot = PitchSpot.forBatter(GOOD, STUMPS, BattingHand.RIGHT);
        LandingEffect across = LandingEffect.of(Delivery.of(SEAMER, BATTER, MatchType.TEST).withLanding(
                new Landing.Pitched(new Trajectory(Angle.ROUND_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE),
                        PitchAttributes.MIDWAY)));
        LandingEffect in = effect(SEAMER, GOOD, STUMPS, 0, Bounce.TRUE, PitchAttributes.MIDWAY);
        assertEquals(in.lbwFactor() * LandingEffect.ACROSS_LBW, across.lbwFactor(), 1e-9);
        assertEquals(in.bowledFactor(), across.bowledFactor());
    }

    @Test
    void bounceAndMovementShiftTheMix() {
        LandingEffect usual = seam(GOOD, CHANNEL);
        LandingEffect low = effect(SEAMER, GOOD, CHANNEL, 4, Bounce.KEPT_LOW, PitchAttributes.MIDWAY);
        LandingEffect steep = effect(SEAMER, GOOD, CHANNEL, 4, Bounce.STEEP, PitchAttributes.MIDWAY);
        LandingEffect moved = effect(SEAMER, GOOD, CHANNEL, -12, Bounce.TRUE, PitchAttributes.MIDWAY);
        assertTrue(low.lbwFactor() > usual.lbwFactor());
        assertTrue(steep.lbwFactor() < usual.lbwFactor());
        assertTrue(moved.bowledFactor() < usual.bowledFactor());
        assertTrue(moved.survivalEdge() < usual.survivalEdge());
        assertEquals(1, moved.stumpedFactor());
    }

    @Test
    void theRoughBringsASpinnerStumpingsAndBatPads() {
        LandingEffect flat = effect(SPINNER, 4, CHANNEL, 15, Bounce.TRUE, PitchAttributes.MIDWAY);
        LandingEffect rough = effect(SPINNER, 4, CHANNEL, 15, Bounce.TRUE, PitchAttributes.WORN);
        assertTrue(rough.stumpedFactor() > flat.stumpedFactor());
        assertTrue(rough.bowledFactor() < flat.bowledFactor());
        assertEquals(PitchAttributes.WORN, rough.surface());
    }

    @Test
    void theMostExtremeLandingStillLeavesSomeCatches() {
        DismissalMix mix = effect(SPINNER, YORKER, STUMPS, 0, Bounce.KEPT_LOW, PitchAttributes.WORN)
                .applyTo(DismissalMix.of(BowlingStyle.FINGER_SPIN, BattingAggression.DEFEND, PitchAttributes.WORN));
        assertEquals(DismissalMix.LEAST_CAUGHT_ROLLS, mix.caught(), 1e-9);
    }

    @Test
    void theCalculatorBowlsTheLanding() {
        Delivery wide = Delivery.of(SEAMER, BATTER, MatchType.TWENTY_OVER)
                .withLanding(landing(GOOD, WIDE, 4, Bounce.TRUE, PitchAttributes.MIDWAY));
        Delivery straight = wide.withLanding(landing(YORKER, STUMPS, 4, Bounce.TRUE, PitchAttributes.MIDWAY));
        assertTrue(count(wide, BallResult::wicket) < count(straight, BallResult::wicket), "wickets");
        assertTrue(count(wide, ball -> ball.extra() != null) > count(straight, ball -> ball.extra() != null),
                "extras");
    }

    @Test
    void aBouncerBeyondTheAllowanceIsANoBall() {
        Delivery bouncer = Delivery.of(SEAMER, BATTER, MatchType.TWENTY_OVER)
                .withLanding(landing(SHORT, STUMPS, 0, Bounce.TRUE, PitchAttributes.MIDWAY));
        assertFalse(LandingEffect.of(bouncer).noBall(), "the first is allowed");
        assertTrue(LandingEffect.of(bouncer.withBouncersBowled(1)).noBall(), "a T20 allows one");
        assertFalse(LandingEffect.of(bouncer.withBouncersBowled(1).withLanding(
                landing(GOOD, STUMPS, 0, Bounce.TRUE, PitchAttributes.MIDWAY))).noBall(), "a good length");
        assertFalse(LandingEffect.of(Delivery.of(SEAMER, BATTER, MatchType.TEST).withBouncersBowled(1)
                .withLanding(bouncer.landing())).noBall(), "a Test allows two");
        assertFalse(LandingEffect.of(Delivery.of(SPINNER, BATTER, MatchType.TWENTY_OVER).withBouncersBowled(1)
                .withLanding(bouncer.landing())).noBall(), "a spinner's long hop");
        assertEquals(count(bouncer.withBouncersBowled(1), ball -> true),
                count(bouncer.withBouncersBowled(1), ball -> ball.extra() == Extra.NO_BALL));
    }

    @Test
    void aBatterWithoutTheTechniqueForItFearsABouncerAtPace() {
        Player tailEnder = Players.named("Tail").batting(20).bowling(70).build();
        Player quick = Players.named("Quick").bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST, 90).build();
        Delivery bouncer = Delivery.of(quick, tailEnder, MatchType.TEST)
                .withLanding(landing(SHORT, STUMPS, 0, Bounce.TRUE, PitchAttributes.MIDWAY));
        double fear = LandingEffect.BOUNCER_FEAR_PER_POINT * (LandingEffect.BOUNCER_FEAR_BELOW - 20);
        LandingEffect against = LandingEffect.of(bouncer);
        LandingEffect specialist = LandingEffect.of(Delivery.of(quick, BATTER, MatchType.TEST)
                .withLanding(bouncer.landing()));
        assertEquals(specialist.survivalEdge() - fear, against.survivalEdge(), 1e-9);
        assertEquals(specialist.scoringEdge() - fear, against.scoringEdge(), 1e-9);
        assertEquals(0, LandingEffect.bouncerFear(tailEnder.battingAttributes(),
                Players.named("Slow").bowling(70, BowlingArm.RIGHT, BowlingStyle.MEDIUM, 70).build()
                        .bowlingAttributes(), Category.MEN), "too slow to fear");
        Delivery fullBall = bouncer.withLanding(landing(GOOD, STUMPS, 0, Bounce.TRUE, PitchAttributes.MIDWAY));
        assertEquals(LandingEffect.of(Delivery.of(quick, BATTER, MatchType.TEST).withLanding(fullBall.landing()))
                .survivalEdge(), LandingEffect.of(fullBall).survivalEdge(), 1e-9, "only a bouncer is feared");
    }

    private static int count(Delivery delivery, Predicate<BallResult> matches) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int count = 0;
        for (int i = 0; i < 50_000; i++) {
            if (matches.test(calculator.calculateBall(delivery))) {
                count++;
            }
        }
        return count;
    }
}
