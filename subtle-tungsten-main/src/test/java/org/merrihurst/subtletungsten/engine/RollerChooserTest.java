package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Roller;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RollerChooserTest {

    private static final PitchArea AREA = new PitchArea(new PitchSpot(6, 0), 1, 5);
    private static final PitchSurface CRACKED = new PitchSurface(PitchType.BALANCED,
            List.of(new PitchFeature.Crack(End.A, AREA), new PitchFeature.Crack(End.B, AREA)));

    @Test
    void theMoistureIsLeftWhereItIsEarlyInAMatch() {
        assertEquals(Roller.LIGHT, RollerChooser.choose(PitchSurface.NEUTRAL, 0.2, 1));
        assertEquals(Roller.NONE,
                RollerChooser.choose(new PitchSurface(PitchType.GREEN_SEAMER, List.of()), 0.2, 2));
    }

    @Test
    void theHeavyRollerMakesBattingEasiestAfterThat() {
        assertEquals(Roller.HEAVY, RollerChooser.choose(PitchSurface.NEUTRAL, 0.4, 2));
        assertEquals(Roller.HEAVY, RollerChooser.choose(PitchSurface.NEUTRAL, 0.9, 4));
    }

    @Test
    void aSideThatMustBatAgainIsCarefulWithACrackedPitch() {
        assertEquals(Roller.LIGHT, RollerChooser.choose(CRACKED, 0.5, 2));
        assertEquals(Roller.HEAVY, RollerChooser.choose(CRACKED, 0.5, 3));
        assertEquals(Roller.HEAVY, RollerChooser.choose(CRACKED, 0.3, 2), "it isn't dry yet");
    }
}
