package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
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

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LandingEffectTest {

    private static final Player SEAMER = new Player("Seamer", new BattingAttributes(10),
            new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM));
    private static final Player SPINNER = new Player("Spinner", new BattingAttributes(10),
            new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN));
    private static final Player BATTER = new Player("Batter", new BattingAttributes(70), new BowlingAttributes(5));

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
        return LandingEffect.of(Delivery.of(bowler, BATTER, MatchType.TEST)
                .withLanding(landing(fromStumps, offside, deviation, bounce, surface)));
    }

    private static LandingEffect seam(double fromStumps, double offside) {
        return effect(SEAMER, fromStumps, offside, LandingEffect.TYPICAL_SEAM_DEVIATION_CM, Bounce.TRUE,
                PitchAttributes.MIDWAY);
    }

    @Test
    void aNeutralLandingChangesNothing() {
        LandingEffect neutral = LandingEffect.of(Delivery.of(SEAMER, BATTER, MatchType.TEST)
                .withPitch(PitchAttributes.WORN));
        assertEquals(new LandingEffect(PitchAttributes.WORN, 0, 0, 1, 1, 1, 1, 1), neutral);
    }

    @Test
    void anAverageSpreadAboutCancelsOut() {
        double[] lengths = {FULL, GOOD, BACK};
        double[] lines = {STUMPS, CHANNEL, WIDE};
        double[] shares = {0.15, 0.7, 0.15};
        double survival = 0;
        double scoring = 0;
        double boundaries = 0;
        double wides = 0;
        double bowled = 0;
        for (int length = 0; length < 3; length++) {
            for (int line = 0; line < 3; line++) {
                LandingEffect effect = seam(lengths[length], lines[line]);
                double share = shares[length] * shares[line];
                survival += share * effect.survivalEdge();
                scoring += share * effect.scoringEdge();
                boundaries += share * effect.boundaryFactor();
                wides += share * effect.wideFactor();
                bowled += share * effect.bowledFactor();
            }
        }
        assertEquals(0, survival, 0.1);
        assertEquals(0, scoring, 0.1);
        assertEquals(1, boundaries, 0.02);
        assertEquals(1, wides, 0.05);
        assertEquals(1, bowled, 0.05);
    }

    @Test
    void lengthAndLineShiftTheEdges() {
        assertTrue(seam(FULL, STUMPS).survivalEdge() < seam(GOOD, CHANNEL).survivalEdge());
        assertTrue(seam(SHORT, WIDE).survivalEdge() > seam(GOOD, CHANNEL).survivalEdge());
        assertTrue(seam(SHORT, WIDE).scoringEdge() > seam(GOOD, CHANNEL).scoringEdge());
        assertTrue(seam(YORKER, STUMPS).bowledFactor() > seam(SHORT, STUMPS).bowledFactor());
        assertTrue(seam(FULL_TOSS, STUMPS).boundaryFactor() > 1);
        assertTrue(seam(GOOD, WIDE).wideFactor() > seam(GOOD, STUMPS).wideFactor());
    }

    @Test
    void nobodyIsLbwToABallPitchedOutsideLeg() {
        assertEquals(0, seam(GOOD, LEG).lbwFactor());
        assertEquals(0, seam(GOOD, DOWN_LEG).lbwFactor());
        assertTrue(seam(FULL_TOSS, LEG).lbwFactor() > 0);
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
