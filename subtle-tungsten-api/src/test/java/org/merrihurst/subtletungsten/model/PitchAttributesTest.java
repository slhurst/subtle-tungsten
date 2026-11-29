package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PitchAttributesTest {

    @Test
    void progressOutsideTheMatchIsClamped() {
        assertEquals(PitchAttributes.FRESH, PitchAttributes.at(-1));
        assertEquals(PitchAttributes.WORN, PitchAttributes.at(2));
    }

    @Test
    void wearsSteadilyFromFreshToWorn() {
        assertEquals(PitchAttributes.FRESH, PitchAttributes.at(0));
        assertEquals(new PitchAttributes(45, 35, 40), PitchAttributes.at(0.5));
        assertEquals(PitchAttributes.WORN, PitchAttributes.at(1));
    }

    @Test
    void midwayIsHalfwayThroughTheMatch() {
        assertEquals(PitchAttributes.at(0.5), PitchAttributes.MIDWAY);
        assertEquals((PitchAttributes.FRESH.spin() + PitchAttributes.WORN.spin()) / 2, PitchAttributes.MIDWAY.spin());
        assertEquals((PitchAttributes.FRESH.unevenBounce() + PitchAttributes.WORN.unevenBounce()) / 2,
                PitchAttributes.MIDWAY.unevenBounce());
    }
}
