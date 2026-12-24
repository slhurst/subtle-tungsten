package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariationOddsTest {

    private static VariationOdds odds(Variation variation, BattingHand hand) {
        PitchSpot spot = new PitchSpot(4, 0);
        return VariationOdds.of(Delivery.of(
                Players.named("Bowler").bowling(70, BowlingArm.RIGHT, BowlingStyle.WRIST_SPIN).build(),
                Players.named("Batter").batting(70, hand).build(), MatchType.TEST)
                .withLanding(new Landing.Pitched(new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE,
                        variation), PitchAttributes.MIDWAY)));
    }

    @Test
    void aStockBallAndOneThatDidntLandChangeNothing() {
        assertSame(VariationOdds.NONE, odds(Variation.STOCK, BattingHand.RIGHT));
        assertSame(VariationOdds.NONE, VariationOdds.of(Delivery.of(Players.player("Bowler"), Players.player("Batter"),
                MatchType.TEST)));
    }

    @ParameterizedTest
    @EnumSource(value = Variation.Kind.class, names = {"TOP_SPINNER", "ARM_BALL", "SLOWER_BALL", "CUTTER"})
    void missingItCostsTheBatterAndPickingItHelps(Variation.Kind kind) {
        VariationOdds missed = odds(new Variation(kind, false), BattingHand.RIGHT);
        VariationOdds picked = odds(new Variation(kind, true), BattingHand.RIGHT);

        assertTrue(missed.survival() < 0 && missed.scoring() < 0, missed.toString());
        assertTrue(picked.survival() > 0 && picked.scoring() > 0, picked.toString());
    }

    @Test
    void aGooglyTakesTheEdgeOfTurningAwayToTheOtherHand() {
        Variation picked = new Variation(Variation.Kind.GOOGLY, true);
        double turn = 2 * AttributeBasedBallCalculator.RATING_FOR_TURNING_AWAY;

        assertEquals(turn, odds(picked, BattingHand.RIGHT).survival() - odds(picked, BattingHand.LEFT).survival(),
                1e-9);
        assertEquals(turn, odds(picked, BattingHand.RIGHT).scoring() - odds(picked, BattingHand.LEFT).scoring(),
                1e-9);
        assertTrue(odds(new Variation(Variation.Kind.GOOGLY, false), BattingHand.RIGHT).survival() < 0);
    }
}
