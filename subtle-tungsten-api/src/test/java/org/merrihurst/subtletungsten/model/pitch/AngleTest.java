package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AngleTest {

    @Test
    void eachAngleIsASideAndAWidth() {
        for (Angle angle : Angle.values()) {
            assertEquals(angle, Angle.of(angle.over(), angle.wide()));
        }
        assertTrue(Angle.OVER_THE_WICKET.over());
        assertFalse(Angle.OVER_THE_WICKET.wide());
        assertFalse(Angle.WIDE_ROUND_THE_WICKET.over());
        assertTrue(Angle.WIDE_ROUND_THE_WICKET.wide());
    }

    @Test
    void overTheWicketARightArmerComesInAtARightHander() {
        assertTrue(Angle.OVER_THE_WICKET.comesIn(BowlingArm.RIGHT, BattingHand.RIGHT));
        assertFalse(Angle.OVER_THE_WICKET.comesIn(BowlingArm.RIGHT, BattingHand.LEFT));
        assertTrue(Angle.ROUND_THE_WICKET.comesIn(BowlingArm.RIGHT, BattingHand.LEFT));
        assertFalse(Angle.ROUND_THE_WICKET.comesIn(BowlingArm.RIGHT, BattingHand.RIGHT));
    }

    @Test
    void aLeftArmerIsTheOtherWayRound() {
        assertFalse(Angle.OVER_THE_WICKET.comesIn(BowlingArm.LEFT, BattingHand.RIGHT));
        assertTrue(Angle.WIDE_OVER_THE_WICKET.comesIn(BowlingArm.LEFT, BattingHand.LEFT));
        assertTrue(Angle.WIDE_ROUND_THE_WICKET.comesIn(BowlingArm.LEFT, BattingHand.RIGHT));
    }
}
