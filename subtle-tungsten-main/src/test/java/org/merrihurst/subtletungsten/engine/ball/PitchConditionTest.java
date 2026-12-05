package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.PitchAttributes;

import static org.junit.jupiter.api.Assertions.*;

class PitchConditionTest {

    @Test
    void aFreshPitchHelpsTheSeamers() {
        assertEquals(new PitchCondition("Fresh pitch", "Movement for the seamers, little turn, true bounce."),
                PitchCondition.of(PitchAttributes.FRESH));
    }

    @Test
    void aWornPitchTurnsAndBouncesUnevenly() {
        assertEquals(new PitchCondition("Worn pitch", "Little seam movement, turn for the spinners, uneven bounce."),
                PitchCondition.of(PitchAttributes.WORN));
    }

    @Test
    void aMidwayPitchOffersNothingMuch() {
        assertEquals(new PitchCondition("Used pitch", "Nothing much either way for bat or ball."),
                PitchCondition.of(PitchAttributes.MIDWAY));
    }
}
