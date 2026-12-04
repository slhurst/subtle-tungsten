package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TossChooserTest {

    private static final PitchAttributes GREEN = new PitchAttributes(TossChooser.GREEN_SEAM, 10, 10);

    @Test
    void batsFirstOnAnOrdinaryPitchInLongerMatches() {
        assertTrue(TossChooser.batsFirst(MatchType.TEST, PitchAttributes.FRESH));
        assertTrue(TossChooser.batsFirst(MatchType.FIFTY_OVER, PitchAttributes.FRESH));
    }

    @Test
    void chasesInAT20() {
        assertFalse(TossChooser.batsFirst(MatchType.TWENTY_OVER, PitchAttributes.FRESH));
    }

    @Test
    void bowlsFirstOnAGreenPitch() {
        for (MatchType type : MatchType.values()) {
            assertFalse(TossChooser.batsFirst(type, GREEN), type.getLabel());
        }
    }
}
