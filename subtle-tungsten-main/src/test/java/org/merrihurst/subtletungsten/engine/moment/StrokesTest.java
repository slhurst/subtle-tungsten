package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Stroke;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Length;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrokesTest {

    private static final Scene PLAYED = new Scene.Played(0, null);

    private static Stroke stroke(int angle, int reach, boolean aerial, Length length, boolean spin) {
        return Strokes.of(PLAYED, new Shot(angle, reach, aerial, null), length, spin);
    }

    @Test
    void shortBallsArePulledCutOrPlayedBack() {
        assertEquals(Stroke.PULL, stroke(-80, 70, false, Length.SHORT, false));
        assertEquals(Stroke.PULL, stroke(-80, 120, true, Length.BACK_OF_LENGTH, false));
        assertEquals(Stroke.CUT, stroke(95, 70, false, Length.SHORT, false));
        assertEquals(Stroke.BACK, stroke(10, 30, false, Length.BACK_OF_LENGTH, false));
        assertEquals(Stroke.BACK, stroke(-160, 30, false, Length.SHORT, false));
        assertEquals(Stroke.BACK, stroke(160, 30, false, Length.SHORT, false));
        assertEquals(Stroke.LOFT, stroke(100, 115, true, Length.SHORT, false));
    }

    @Test
    void fullBallsAreDrivenLoftedSweptOrPushed() {
        assertEquals(Stroke.DRIVE, stroke(30, 100, false, Length.FULL, false));
        assertEquals(Stroke.DRIVE, stroke(-30, 60, false, Length.GOOD, false));
        assertEquals(Stroke.FORWARD, stroke(30, 20, false, Length.GOOD, false));
        assertEquals(Stroke.FORWARD, stroke(120, 80, false, Length.FULL, false));
        assertEquals(Stroke.LOFT, stroke(-20, 118, true, Length.FULL, false));
        // Only a spinner is swept, and a catch close in isn't lofted
        assertEquals(Stroke.SWEEP, stroke(-100, 70, false, Length.FULL, true));
        assertEquals(Stroke.FORWARD, stroke(-100, 70, false, Length.FULL, false));
        assertEquals(Stroke.FORWARD, stroke(-160, 70, false, Length.FULL, true));
        assertEquals(Stroke.FORWARD, stroke(-40, 30, true, Length.YORKER, true));
    }

    @Test
    void ballsThatBeatTheBatAreMissedAndEdgesArePlayedAt() {
        Shot behind = new Shot(160, 28, true, null);
        Scene edge = new Scene.Caught("SECOND_SLIP", Vec.onGround(3, 20), true);
        assertEquals(Stroke.MISS, Strokes.of(new Scene.Bowled(), Shot.NOWHERE, Length.GOOD, false));
        assertEquals(Stroke.PADDED, Strokes.of(new Scene.Lbw(), Shot.NOWHERE, Length.GOOD, false));
        assertEquals(Stroke.FORWARD, Strokes.of(edge, behind, Length.GOOD, false));
        assertEquals(Stroke.BACK, Strokes.of(edge, behind, Length.SHORT, false));
    }

    @Test
    void batterComesForwardOnlyToTheForwardStrokes() {
        assertTrue(Strokes.forward(Stroke.DRIVE) && Strokes.forward(Stroke.SWEEP) && Strokes.forward(Stroke.LOFT)
                && Strokes.forward(Stroke.FORWARD));
        assertFalse(Strokes.forward(Stroke.BACK) || Strokes.forward(Stroke.CUT) || Strokes.forward(Stroke.PULL)
                || Strokes.forward(Stroke.LEAVE) || Strokes.forward(Stroke.MISS)
                || Strokes.forward(Stroke.PADDED));
    }

    @Test
    void anUnorthodoxShotIsDrawnAsItselfUnlessItMissed() {
        Shot fine = new Shot(-140, 90, true, null);
        assertEquals(Stroke.RAMP, Strokes.of(PLAYED, fine.with(ShotKind.RAMP), Length.SHORT, false));
        assertEquals(Stroke.REVERSE_SWEEP, Strokes.of(PLAYED, fine.with(ShotKind.REVERSE_SWEEP), Length.FULL, true));
        assertEquals(Stroke.SWITCH_HIT, Strokes.of(PLAYED, fine.with(ShotKind.SWITCH_HIT), Length.FULL, true));
        assertEquals(Stroke.MISS, Strokes.of(new Scene.Bowled(), Shot.NOWHERE.with(ShotKind.RAMP), Length.GOOD, false));
        assertTrue(Strokes.forward(Stroke.RAMP) && Strokes.forward(Stroke.REVERSE_SWEEP)
                && Strokes.forward(Stroke.SWITCH_HIT));
    }
}
