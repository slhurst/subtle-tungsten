package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.pitch.RollerEffect;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RollerConditionTest {

    private static final PitchArea AREA = new PitchArea(new PitchSpot(6, 0), 1, 5);
    private static final PitchSurface CRACKED = new PitchSurface(PitchType.BALANCED,
            List.of(new PitchFeature.Crack(End.A, AREA), new PitchFeature.Crack(End.B, AREA)));

    @Test
    void saysWhatTheRollersAreDoing() {
        assertEquals("", RollerCondition.now(RollerEffect.NONE));
        assertEquals(" The heavy roller has flattened it for now.",
                RollerCondition.now(new RollerEffect(Roller.HEAVY, 1, 0, 0)));
        assertEquals(" The light roller has flattened it a little for now, but it brought up some moisture for the"
                + " seamers.", RollerCondition.now(new RollerEffect(Roller.LIGHT, 0.5, 0.3, 0)));
        assertEquals(" The light roller's flattening is wearing off, but rolling has hastened its break-up.",
                RollerCondition.now(new RollerEffect(Roller.LIGHT, 0.1, 0, 0.5)));
        assertEquals(" Rolling has hastened its break-up.",
                RollerCondition.now(new RollerEffect(Roller.NONE, 0, 0, 0.5)));
        assertEquals("", RollerCondition.now(new RollerEffect(Roller.NONE, 0, 0, 0.05)));
    }

    @Test
    void saysWhatEachWouldDo() {
        assertEquals("Leaves the pitch as it is.", RollerCondition.expected(Roller.NONE, CRACKED, 0.8));
        assertEquals("Flattens the pitch for an hour or so, but brings up moisture for the seamers.",
                RollerCondition.expected(Roller.HEAVY, CRACKED, 0.1));
        assertEquals("Flattens the pitch a little for an hour or so.",
                RollerCondition.expected(Roller.LIGHT, CRACKED, 0.38));
        assertEquals("Flattens the pitch for an hour or so, but hastens its break-up after that.",
                RollerCondition.expected(Roller.HEAVY, CRACKED, 0.8));
    }

    @Test
    void saysWhoUsedOne() {
        assertNull(RollerCondition.used(Roller.NONE, "Kent", "the innings", CRACKED, 0.5));
        assertEquals("Kent had the heavy roller on the pitch before the innings, which may have brought up some"
                + " moisture", RollerCondition.used(Roller.HEAVY, "Kent", "the innings", CRACKED, 0.1));
        assertEquals("Kent had the light roller on the pitch before the day's play, which should flatten it for a"
                + " while", RollerCondition.used(Roller.LIGHT, "Kent", "the day's play", CRACKED, 0.38));
        assertEquals("Kent had the heavy roller on the pitch before the innings, which should flatten it for now but"
                + " hasten its break-up", RollerCondition.used(Roller.HEAVY, "Kent", "the innings", CRACKED, 0.8));
    }

    @Test
    void aRolledPitchIsStillAsWornAsItWas() {
        RollerEffect heavy = new RollerEffect(Roller.HEAVY, 1, 0, 0);
        PitchCondition unrolled = PitchCondition.of(PitchSurface.NEUTRAL, PitchAttributes.WORN, 0.9);
        PitchCondition rolled = PitchCondition.of(PitchSurface.NEUTRAL, PitchAttributes.WORN, 0.9, heavy);

        assertEquals(unrolled.name(), rolled.name());
        assertTrue(rolled.detail().endsWith(" The heavy roller has flattened it for now."), rolled.detail());
        assertEquals(unrolled,
                PitchCondition.of(PitchSurface.NEUTRAL, PitchAttributes.WORN, 0.9, RollerEffect.NONE));
    }
}
