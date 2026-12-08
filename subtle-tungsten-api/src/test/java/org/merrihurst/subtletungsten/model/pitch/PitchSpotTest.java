package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PitchSpotTest {

    @Test
    void aRightHandersOffSideIsOnTheBowlersLeft() {
        PitchSpot spot = PitchSpot.forBatter(6, 20, BattingHand.RIGHT);
        assertEquals(-20, spot.lineCm());
        assertEquals(20, spot.offsideCm(BattingHand.RIGHT));
    }

    @Test
    void outsideOneHandersOffStumpIsOutsideTheOthersLegStump() {
        PitchSpot spot = PitchSpot.forBatter(6, 20, BattingHand.LEFT);
        assertEquals(20, spot.lineCm());
        assertEquals(20, spot.offsideCm(BattingHand.LEFT));
        assertEquals(-20, spot.offsideCm(BattingHand.RIGHT));
    }

    @Test
    void movesByMetresAlongAndCentimetresAcross() {
        assertEquals(new PitchSpot(7.5, -5), new PitchSpot(6, 10).plus(1.5, -15));
    }

    @Test
    void aSpotMustBeSomewhere() {
        assertThrows(IllegalArgumentException.class, () -> new PitchSpot(Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new PitchSpot(6, Double.POSITIVE_INFINITY));
    }
}
