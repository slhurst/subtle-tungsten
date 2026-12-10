package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WideLinesTest {

    private static PitchSpot offside(double cm, BattingHand hand) {
        return PitchSpot.forBatter(6, cm, hand);
    }

    @Test
    void testUmpiresAreTheLeastStrict() {
        assertSame(WideLines.TEST, WideLines.of(MatchType.TEST));
        assertSame(WideLines.FIFTY_OVER, WideLines.of(MatchType.FIFTY_OVER));
        assertSame(WideLines.TWENTY_OVER, WideLines.of(MatchType.TWENTY_OVER));
        for (WideLines limited : new WideLines[]{WideLines.FIFTY_OVER, WideLines.TWENTY_OVER}) {
            assertTrue(limited.offsideCm() < WideLines.TEST.offsideCm());
            assertTrue(limited.legsideCm() < WideLines.TEST.legsideCm());
            // A ball down the leg side is called sooner than one outside off
            assertTrue(limited.legsideCm() < limited.offsideCm());
        }
    }

    @Test
    void aBallBeyondEitherLineIsWide() {
        WideLines lines = new WideLines(45, 28);
        for (BattingHand hand : BattingHand.values()) {
            assertTrue(lines.isWide(offside(46, hand), hand));
            assertTrue(lines.isWide(offside(-29, hand), hand));
            assertFalse(lines.isWide(offside(45, hand), hand));
            assertFalse(lines.isWide(offside(-28, hand), hand));
            assertFalse(lines.isWide(offside(0, hand), hand));
        }
    }

    @Test
    void theLinesFollowTheBattersHand() {
        WideLines lines = new WideLines(45, 28);
        // Far down a right-hander's leg side is outside a left-hander's off stump, but not past the off-side line
        PitchSpot spot = offside(-35, BattingHand.RIGHT);
        assertTrue(lines.isWide(spot, BattingHand.RIGHT));
        assertFalse(lines.isWide(spot, BattingHand.LEFT));
    }

    @Test
    void aLineMustBeOutsideTheStumps() {
        assertThrows(IllegalArgumentException.class, () -> new WideLines(10, 28));
        assertThrows(IllegalArgumentException.class, () -> new WideLines(45, 0));
        assertThrows(IllegalArgumentException.class, () -> new WideLines(Double.NaN, 28));
    }
}
