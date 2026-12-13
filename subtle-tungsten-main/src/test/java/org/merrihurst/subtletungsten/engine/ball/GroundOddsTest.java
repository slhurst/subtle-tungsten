package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;
import java.util.OptionalLong;
import java.util.SplittableRandom;
import java.util.function.Function;
import java.util.function.LongFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroundOddsTest {

    private static final Player BOWLER = Players.named("Bowler").batting(10)
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST).build();
    private static final Player BATTER = Players.named("Batter").batting(70).bowling(5).build();

    private static Delivery at(double metres) {
        return Delivery.of(BOWLER, BATTER, MatchType.TWENTY_OVER).withPhase(InningsPhase.DEATH_OVERS)
                .withGround(new GroundEffect(Boundary.round(metres)));
    }

    @Test
    void theReferenceGroundChangesNothing() {
        assertEquals(GroundOdds.NEUTRAL, GroundOdds.at(Boundary.REFERENCE_M));
        assertEquals(GroundOdds.NEUTRAL, GroundOdds.of(Delivery.of(BOWLER, BATTER, MatchType.TEST)));
        assertEquals(BallOdds.Approach.NEUTRAL, GroundOdds.NEUTRAL.scoring());
        assertEquals(1, GroundOdds.NEUTRAL.wickets(0.4));
    }

    @Test
    void aShortBoundaryGivesMoreFoursAndSixesAndFewerCatchesInTheDeep() {
        GroundOdds shortGround = GroundOdds.at(62);
        GroundOdds longGround = GroundOdds.at(75);
        assertTrue(shortGround.boundaryFactor() > 1 && shortGround.sixFactor() > 1
                && shortGround.deepCatchFactor() < 1);
        assertTrue(longGround.boundaryFactor() < 1 && longGround.sixFactor() < 1 && longGround.deepCatchFactor() > 1);
    }

    @Test
    void sixesMoveByAboutAThirdAndCatchesInTheDeepByAboutAFifth() {
        GroundOdds shortGround = GroundOdds.at(62);
        GroundOdds longGround = GroundOdds.at(75);
        assertEquals(1.33, shortGround.boundaryFactor() * shortGround.sixFactor(), 1e-9);
        assertEquals(0.615, longGround.boundaryFactor() * longGround.sixFactor(), 1e-9);
        assertEquals(0.79, shortGround.deepCatchFactor(), 1e-9);
        assertEquals(1.245, longGround.deepCatchFactor(), 1e-9);
    }

    @Test
    void noRopeTakesAwayEveryBoundaryOrCatch() {
        GroundOdds far = GroundOdds.at(500);
        GroundOdds near = GroundOdds.at(1);
        assertEquals(GroundOdds.at(GroundOdds.LONGEST_M), far);
        assertEquals(GroundOdds.at(GroundOdds.SHORTEST_M), near);
        assertTrue(far.boundaryFactor() * far.sixFactor() > 0);
        assertTrue(near.deepCatchFactor() > 0);
    }

    @Test
    void theWicketsMoveOnlyByTheCatchesInTheDeep() {
        GroundOdds longGround = GroundOdds.at(75);
        assertEquals(1, longGround.wickets(0));
        assertEquals(1 + 0.25 * 0.245, longGround.wickets(0.25), 1e-9);
        assertTrue(GroundOdds.at(62).wickets(0.25) < 1);
    }

    @Test
    void aGroundIsJudgedByItsRope() {
        MatchGround ground = new MatchGround("Kennet Park", Boundary.round(64), OptionalLong.empty());
        assertEquals(new GroundEffect(Boundary.round(64)), GroundEffect.of(ground));
        assertEquals(64, GroundEffect.of(ground).distanceM(Zone.STRAIGHT, null));
        assertSame(Boundary.REFERENCE, GroundEffect.NEUTRAL.boundary());
        assertThrows(NullPointerException.class, () -> new GroundEffect(null));
    }

    /**
     * A ball at a ground built afresh at the reference distance draws exactly what one at {@link GroundEffect#NEUTRAL}
     * does, in every calculator, so the seeded simulations don't change.
     */
    @Test
    void aGroundAtTheReferenceDistanceDrawsAsTheNeutralOne() {
        Delivery neutral = Delivery.of(BOWLER, BATTER, MatchType.TWENTY_OVER).withPhase(InningsPhase.POWERPLAY)
                .withField(FieldEffect.of(FieldPreset.DEFENSIVE.field(InningsPhase.POWERPLAY, BowlingStyle.FAST)));
        Delivery rebuilt = neutral.withGround(new GroundEffect(Boundary.round(Boundary.REFERENCE_M)));
        for (LongFunction<BallCalculator> calculator : List.<LongFunction<BallCalculator>>of(
                AttributeBasedBallCalculator::new, ProbabilityBasedBallCalculator::new)) {
            BallCalculator one = calculator.apply(9);
            BallCalculator other = calculator.apply(9);
            for (int i = 0; i < 20_000; i++) {
                assertEquals(one.calculateBall(neutral), other.calculateBall(rebuilt));
            }
        }
    }

    private record Counts(int sixes, int fours, int wickets, int caught) {
    }

    private static Counts bowl(BallCalculator calculator, Delivery delivery) {
        int sixes = 0;
        int fours = 0;
        int wickets = 0;
        int caught = 0;
        for (int i = 0; i < 400_000; i++) {
            BallResult ball = calculator.calculateBall(delivery);
            sixes += ball.batterRuns() == 6 ? 1 : 0;
            fours += ball.batterRuns() == 4 ? 1 : 0;
            wickets += ball.wicket() ? 1 : 0;
            caught += ball.wicketType() == WicketType.CAUGHT ? 1 : 0;
        }
        return new Counts(sixes, fours, wickets, caught);
    }

    private static void checkCalculator(Function<Long, BallCalculator> calculator) {
        Counts shortGround = bowl(calculator.apply(3L), at(62));
        Counts reference = bowl(calculator.apply(3L), at(Boundary.REFERENCE_M));
        Counts longGround = bowl(calculator.apply(3L), at(75));
        // The boundaries' weight is shared out against the other runs, so the 6s move by a little less than their weight
        assertEquals(1.3, (double) shortGround.sixes() / reference.sixes(), 0.07);
        assertEquals(0.67, (double) longGround.sixes() / reference.sixes(), 0.07);
        // In a T20, where sixes are commonest, a short boundary turns about as many 4s into 6s as it adds
        assertTrue(shortGround.fours() + shortGround.sixes() > longGround.fours() + longGround.sixes(),
                "more shots reach a short boundary");
        assertEquals(1, (double) shortGround.fours() / longGround.fours(), 0.1);
        assertTrue(shortGround.wickets() < reference.wickets() && reference.wickets() < longGround.wickets());
        assertEquals(longGround.wickets() - reference.wickets(), longGround.caught() - reference.caught(),
                reference.wickets() * 0.02, "the wickets a long boundary adds are catches");
    }

    @Slow
    @Test
    void theAttributeBasedCalculatorPlaysTheGround() {
        checkCalculator(AttributeBasedBallCalculator::new);
    }

    @Slow
    @Test
    void theProbabilityBasedCalculatorPlaysTheGround() {
        checkCalculator(ProbabilityBasedBallCalculator::new);
    }

    @Test
    void theWicketLikelyCalculatorCatchesMoreOnALongGround() {
        Counts reference = bowl(new WicketLikelyBallCalculator(new SplittableRandom(5)),
                at(Boundary.REFERENCE_M));
        Counts longGround = bowl(new WicketLikelyBallCalculator(new SplittableRandom(5)), at(75));
        assertTrue(longGround.wickets() > reference.wickets());
        assertEquals(new WicketOnlyBallCalculator().calculateBall(at(75)),
                new WicketOnlyBallCalculator().calculateBall(at(Boundary.REFERENCE_M)));
    }

    @Test
    void aShotIsHitTowardsTheSideOfTheGroundItsBatterFaces() {
        GroundEffect towardsA = new GroundEffect(Boundary.REFERENCE, End.A);
        GroundEffect towardsB = towardsA.bowledTowards(End.B);
        // Bowled towards A, the striker is at A's end, so a straight hit goes beyond B
        assertEquals(180, towardsA.bearing(0, BattingHand.RIGHT), 1e-9);
        assertEquals(90, towardsA.bearing(90, BattingHand.RIGHT), 1e-9);
        assertEquals(270, towardsA.bearing(90, BattingHand.LEFT), 1e-9);
        assertEquals(0, towardsB.bearing(0, BattingHand.RIGHT), 1e-9);
        assertEquals(-90, towardsB.bearing(90, BattingHand.RIGHT), 1e-9);
        assertSame(towardsA, towardsA.bowledTowards(End.A));
    }

    @Test
    void theRopesDistanceIsTheOneWhereTheShotIsAimed() {
        GroundEffect ground = new GroundEffect(Boundary.shaped(74, 64, 0));
        assertEquals(74, ground.distanceM(Zone.STRAIGHT, BattingHand.RIGHT), 1e-9);
        assertTrue(ground.distanceM(Zone.POINT, BattingHand.RIGHT) < 66);
        assertEquals(64, new GroundEffect(Boundary.round(64)).distanceM(Zone.POINT, BattingHand.LEFT));
    }

    @Test
    void aShotAimedAtAShortSquareBoundaryIsLikelierASixThanOneAimedStraightDownALongOne() {
        Delivery ball = at(68).withGround(new GroundEffect(Boundary.shaped(76, 62, 0)));
        GroundOdds square = GroundOdds.of(ball.withTowards(Zone.SQUARE_LEG));
        GroundOdds straight = GroundOdds.of(ball.withTowards(Zone.STRAIGHT));
        assertTrue(square.boundaryFactor() * square.sixFactor() > 1, square.toString());
        assertTrue(straight.boundaryFactor() * straight.sixFactor() < 1, straight.toString());
        assertTrue(square.deepCatchFactor() < straight.deepCatchFactor());
    }

    @Test
    void anUnaimedBallsSixesGoWhereSixesUsuallyGo() {
        // Sixes go mostly in front of square, so a ground short straight and long square gives more of them than
        // the same ground turned round, though the 4s, which go everywhere, change less
        GroundOdds shortStraight = GroundOdds.of(at(68).withGround(new GroundEffect(Boundary.shaped(62, 74, 0))));
        GroundOdds shortSquare = GroundOdds.of(at(68).withGround(new GroundEffect(Boundary.shaped(74, 62, 0))));
        assertTrue(shortStraight.boundaryFactor() * shortStraight.sixFactor()
                > shortSquare.boundaryFactor() * shortSquare.sixFactor());
    }
}
