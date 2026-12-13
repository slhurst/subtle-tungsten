package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchRequestTest {

    @Test
    void anExtremeRequestIsForAPitchThatFavoursOneSortOfBowler() {
        assertTrue(PitchRequest.of(PitchType.DUSTBOWL).extreme());
        assertTrue(PitchRequest.of(PitchType.GREEN_SEAMER).extreme());
        assertFalse(PitchRequest.of(PitchType.ROAD).extreme());
        assertFalse(PitchRequest.AS_IT_COMES.extreme());
    }

    @Test
    void askingForNothingTakesThePitchAsItComes() {
        assertEquals(PitchRequest.AS_IT_COMES, PitchRequest.of(null));
        assertEquals(Optional.empty(), PitchRequest.AS_IT_COMES.asked());
        assertEquals(Optional.of(PitchType.ROAD), PitchRequest.of(PitchType.ROAD).asked());
    }
}
