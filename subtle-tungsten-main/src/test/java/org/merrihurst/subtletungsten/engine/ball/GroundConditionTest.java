package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GroundConditionTest {

    private static MatchGround ground(Boundary boundary) {
        return new MatchGround("The Parks", boundary, OptionalLong.empty());
    }

    @Test
    void theNeutralGroundIsRoundAndOfTheUsualSize() {
        GroundCondition neutral = GroundCondition.of(MatchGround.NEUTRAL, End.A, BattingHand.RIGHT);
        assertEquals("Neutral ground", neutral.name());
        assertEquals("A ground of the usual size. The rope is 68 m away all round.", neutral.detail());
    }

    @Test
    void aSmallGroundGivesMoreSixesAndABigOneFewer() {
        assertEquals("A small ground: more sixes, and fewer catches in the deep. The rope is 62 m away all round.",
                GroundCondition.of(ground(Boundary.round(62)), End.A, BattingHand.RIGHT).detail());
        assertEquals("A big ground: fewer sixes, and more catches in the deep. The rope is 74 m away all round.",
                GroundCondition.of(ground(Boundary.round(74)), End.A, BattingHand.RIGHT).detail());
    }

    @Test
    void aGroundLongerStraightThanSquareSaysBoth() {
        assertEquals("A ground of the usual size. The rope is 72 m straight and 64 m square.",
                GroundCondition.of(ground(Boundary.shaped(72, 64, 0)), End.A, BattingHand.RIGHT).detail());
    }

    @Test
    void theShortSquareBoundarySwapsSidesWithTheEndAndTheHand() {
        // Shorter towards bearing 90, a right-hander's off side when the ball is bowled towards end A
        MatchGround offCentre = ground(Boundary.shaped(70, 66, 6));
        String offSide = "A ground of the usual size. The rope is 70 m straight and 69 m square, with a short boundary"
                + " of 63 m on the right-hander's off side from this end.";
        assertEquals(offSide, GroundCondition.of(offCentre, End.A, BattingHand.RIGHT).detail());
        assertEquals(offSide.replace("right-hander's off", "right-hander's leg"),
                GroundCondition.of(offCentre, End.B, BattingHand.RIGHT).detail());
        assertEquals(offSide.replace("right-hander's off", "left-hander's leg"),
                GroundCondition.of(offCentre, End.A, BattingHand.LEFT).detail());
    }

    @Test
    void aGroundsDimensionsAreItsRopeStraightAndSquare() {
        assertEquals("68 m all round", GroundCondition.dimensions(Boundary.REFERENCE));
        assertEquals("72 m straight and 64 m square", GroundCondition.dimensions(Boundary.shaped(72, 64, 0)));
        assertEquals("70 m straight, and 63 and 69 m square", GroundCondition.dimensions(Boundary.shaped(70, 66, 6)));
    }
}
