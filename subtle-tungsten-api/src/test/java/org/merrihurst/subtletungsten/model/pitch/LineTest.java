package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.merrihurst.subtletungsten.model.pitch.PitchSpot.HALF_STUMPS_CM;

class LineTest {

    private static Line line(double offsideCm) {
        return Line.of(PitchSpot.forBatter(6, offsideCm, BattingHand.RIGHT), BattingHand.RIGHT);
    }

    @Test
    void runsFromWideDownLegToWideOutsideOff() {
        assertEquals(Line.WIDE_DOWN_LEG, line(-60));
        assertEquals(Line.LEG, line(-25));
        assertEquals(Line.STUMPS, line(0));
        assertEquals(Line.OFF_CHANNEL, line(25));
        assertEquals(Line.WIDE_OUTSIDE_OFF, line(60));
    }

    @Test
    void theEdgesOfTheStumpsAreOnTheStumps() {
        assertEquals(Line.STUMPS, line(HALF_STUMPS_CM));
        assertEquals(Line.STUMPS, line(-HALF_STUMPS_CM));
        assertEquals(Line.OFF_CHANNEL, line(HALF_STUMPS_CM + Line.CHANNEL_CM));
        assertEquals(Line.LEG, line(-HALF_STUMPS_CM - Line.CHANNEL_CM));
    }

    @Test
    void theSameSpotIsADifferentLineForEachHand() {
        PitchSpot spot = new PitchSpot(6, 25);
        assertEquals(Line.OFF_CHANNEL, Line.of(spot, BattingHand.LEFT));
        assertEquals(Line.LEG, Line.of(spot, BattingHand.RIGHT));
    }

    @Test
    void theMiddleOfEachLineIsThatLine() {
        for (Line line : Line.values()) {
            assertEquals(line, line(line.middleOffsideCm()));
        }
        assertEquals(HALF_STUMPS_CM, Line.STUMPS.halfWidthCm());
        assertEquals(Line.CHANNEL_CM / 2, Line.OFF_CHANNEL.halfWidthCm());
    }
}
