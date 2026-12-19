package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class WomensOddsTest {

    private static final Player BOWLER = Players.named("Bowler").batting(10)
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM).build();
    private static final Player BATTER = Players.named("Batter").batting(70, BattingHand.LEFT).bowling(5).build();

    /**
     * Saying a ball is a man's must change nothing, so a women's change that leaks into the men's game is caught here,
     * before the determinism test has to.
     */
    @Test
    void aMensBallSaidToBeMensPlaysExactlyAsBefore() {
        for (MatchType matchType : MatchType.values()) {
            AttributeBasedBallCalculator unsaid = new AttributeBasedBallCalculator(11);
            AttributeBasedBallCalculator said = new AttributeBasedBallCalculator(11);
            SplittableRandom situations = new SplittableRandom(3);
            for (int i = 0; i < 3000; i++) {
                Delivery delivery = Delivery.of(BOWLER, BATTER, matchType)
                        .withBallAge(situations.nextInt(80))
                        .withPhase(InningsPhase.values()[situations.nextInt(InningsPhase.values().length)])
                        .withAggression(BattingAggression.values()[situations.nextInt(3)])
                        .withGround(new GroundEffect(Boundary.round(situations.nextInt(60, 77))));
                assertEquals(unsaid.calculateBall(delivery), said.calculateBall(delivery.withCategory(Category.MEN)),
                        matchType + " ball " + i);
            }
        }
    }

    @Test
    void theMensOddsAreTheMensTables() {
        for (MatchType matchType : MatchType.values()) {
            assertSame(BallOdds.of(matchType), BallOdds.of(matchType, Category.MEN));
            assertNotSame(BallOdds.of(matchType), BallOdds.of(matchType, Category.WOMEN));
        }
    }

    @Test
    void womenHitFarFewerSixesAndFewerRunsAtTheirOwnReferenceGround() {
        for (MatchType matchType : List.of(MatchType.FIFTY_OVER, MatchType.TWENTY_OVER)) {
            int[] men = runs(Delivery.of(BOWLER, BATTER, matchType));
            Player woman = Players.named("Bowler").batting(10)
                    .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM,
                            BowlingStyle.FAST_MEDIUM.typicalSpeedInMph(Category.WOMEN)).build();
            int[] women = runs(Delivery.of(woman, BATTER, matchType).withCategory(Category.WOMEN)
                    .withGround(GroundEffect.neutral(Category.WOMEN)));
            assertTrue(women[6] * 2 < men[6], matchType + ": " + women[6] + " sixes against " + men[6]);
            assertTrue(women[0] < men[0], matchType + ": " + women[0] + " runs against " + men[0]);
        }
    }

    /**
     * @return the total runs, then how many balls went for each number of runs from 1 to 6
     */
    private static int[] runs(Delivery delivery) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(5);
        int[] counts = new int[7];
        for (int i = 0; i < 20_000; i++) {
            BallResult ball = calculator.calculateBall(delivery);
            counts[0] += ball.runs();
            if (ball.extra() == null && ball.batterRuns() > 0) {
                counts[ball.batterRuns()]++;
            }
        }
        return counts;
    }

    @Test
    void aWomensMatchHasMoreBowledsStumpingsAndRunOuts() {
        DismissalMix mens = DismissalMix.of(BowlingStyle.FINGER_SPIN, BattingAggression.NEUTRAL,
                org.merrihurst.subtletungsten.model.PitchAttributes.MIDWAY, MatchType.FIFTY_OVER, 20);
        DismissalMix womens = BallOdds.of(MatchType.FIFTY_OVER, Category.WOMEN).dismissals(mens);

        assertTrue(womens.bowled() > mens.bowled());
        assertTrue(womens.stumped() > mens.stumped());
        assertTrue(womens.runOut() > mens.runOut());
        assertTrue(womens.caught() < mens.caught());
        assertSame(mens, BallOdds.of(MatchType.FIFTY_OVER).dismissals(mens));
    }

    @Test
    void aShiftNeverLeavesTooFewCatches() {
        DismissalMix shifted = new DismissalMix(40, 30, 10, 5).shifted(new DismissalMix.Shift(2, 2, 2, 2));
        assertEquals(DismissalMix.LEAST_CAUGHT_ROLLS, shifted.caught(), 1e-9);
    }

    @Test
    void aQuickWomanTroublesAWeakHookerAsAQuickManDoes() {
        Player weak = Players.named("Weak").batting(70).shortBall(40).build();
        Player man = Players.named("M").bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST, 90).build();
        Player woman = Players.named("W").bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST, 73).build();

        double mens = AttributeBasedBallCalculator.shortBallEdge(weak.battingAttributes(), man.bowlingAttributes());
        assertTrue(mens < 0);
        assertEquals(mens, AttributeBasedBallCalculator.shortBallEdge(weak.battingAttributes(),
                woman.bowlingAttributes(), Category.WOMEN));
        // Judged as a man, she's too slow for her bouncer to trouble anyone
        assertEquals(0, AttributeBasedBallCalculator.shortBallEdge(weak.battingAttributes(),
                woman.bowlingAttributes()), 1e-9);
    }

    @Test
    void aGroundIsJudgedAgainstItsCategorysReference() {
        GroundEffect ground = new GroundEffect(Boundary.round(62));
        assertSame(ground, ground.judgedAs(Category.MEN));
        assertEquals(Boundary.WOMEN_REFERENCE_M, ground.judgedAs(Category.WOMEN).referenceM());
        assertEquals(ground.judgedAs(Category.WOMEN), ground.judgedAs(Category.WOMEN).judgedAs(Category.WOMEN));
        assertSame(GroundEffect.NEUTRAL, GroundEffect.neutral(Category.MEN));
        // The women's reference ground changes nothing in the women's game, as the men's does in theirs
        Delivery delivery = Delivery.of(BOWLER, BATTER, MatchType.TWENTY_OVER)
                .withGround(GroundEffect.neutral(Category.WOMEN));
        assertEquals(GroundOdds.NEUTRAL, GroundOdds.of(delivery));
        assertEquals(1, GroundEffect.neutral(Category.WOMEN).deepCatchFactor(
                org.merrihurst.subtletungsten.model.field.Zone.COVER, BattingHand.RIGHT));
        assertTrue(GroundOdds.of(delivery.withGround(new GroundEffect(Boundary.round(58))
                .judgedAs(Category.WOMEN))).boundaryFactor() > 1);
    }
}
