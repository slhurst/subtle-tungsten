package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.PitchAttributes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RollerEffectTest {

    private static final int TEST = 450;
    private static final PitchArea AREA = new PitchArea(new PitchSpot(6, 0), 1, 5);
    private static final PitchSurface CRACKED = new PitchSurface(PitchType.DUSTBOWL, List.of(
            new PitchFeature.Crack(End.A, AREA), new PitchFeature.Crack(End.B, AREA),
            new PitchFeature.Crack(End.A, new PitchArea(new PitchSpot(4, 0), 1, 5))));

    private static RollerEffect effect(PitchSurface surface, int elapsed, Rolled... rollings) {
        return RollerEffect.of(List.of(rollings), surface, elapsed, TEST);
    }

    private static Rolled rolled(int elapsed, Roller roller) {
        return new Rolled(0, elapsed, roller);
    }

    @Test
    void aPitchLeftAlonePlaysAsItWould() {
        assertSame(RollerEffect.NONE, effect(CRACKED, 200));
        assertSame(RollerEffect.NONE, effect(CRACKED, 200, rolled(200, Roller.NONE)));
        assertSame(PitchAttributes.WORN, RollerEffect.NONE.apply(PitchAttributes.WORN));
    }

    @Test
    void theHeavyRollerFlattensThePitchForAWhile() {
        Rolled heavy = rolled(180, Roller.HEAVY);
        PitchAttributes atFirst = effect(PitchSurface.NEUTRAL, 180, heavy).apply(PitchAttributes.WORN);
        PitchAttributes later = effect(PitchSurface.NEUTRAL, 190, heavy).apply(PitchAttributes.WORN);

        assertTrue(atFirst.unevenBounce() < later.unevenBounce());
        assertTrue(later.unevenBounce() < PitchAttributes.WORN.unevenBounce());
        assertTrue(atFirst.spin() < PitchAttributes.WORN.spin());
        assertSame(RollerEffect.NONE, effect(PitchSurface.NEUTRAL, 180 + RollerEffect.LASTS_OVERS, heavy),
                "before the pitch has dried out, nothing is left of it");
    }

    @Test
    void theHeavyRollerBringsUpMoistureOnlyEarlyInAMatch() {
        RollerEffect early = effect(PitchSurface.NEUTRAL, 45, rolled(45, Roller.HEAVY));

        assertTrue(early.moisture() > 0.5);
        assertTrue(early.apply(PitchAttributes.FRESH).seamMovement() > PitchAttributes.FRESH.seamMovement());
        assertEquals(0, effect(PitchSurface.NEUTRAL, 180, rolled(180, Roller.HEAVY)).moisture());
    }

    @Test
    void rollingADryCrackedPitchHastensItsBreakUpForGood() {
        Rolled heavy = rolled(360, Roller.HEAVY);
        RollerEffect atFirst = effect(CRACKED, 360, heavy);
        RollerEffect after = effect(CRACKED, 400, heavy);

        assertEquals(0, atFirst.breakUp());
        assertEquals(Roller.NONE, after.latest());
        assertTrue(after.apply(PitchAttributes.WORN).unevenBounce() > PitchAttributes.WORN.unevenBounce());
        assertTrue(after.apply(PitchAttributes.WORN).spin() > PitchAttributes.WORN.spin());
        assertEquals(after, effect(CRACKED, 449, heavy));
        assertTrue(effect(PitchSurface.NEUTRAL, 400, heavy).breakUp() < after.breakUp(), "without cracks");
    }

    @Test
    void theLightRollerDoesLessOfEverything() {
        for (int at : new int[] {45, 360}) {
            for (int later : new int[] {0, 5, 40}) {
                RollerEffect light = effect(CRACKED, at + later, rolled(at, Roller.LIGHT));
                RollerEffect heavy = effect(CRACKED, at + later, rolled(at, Roller.HEAVY));
                assertEquals(heavy.flattening() / 2, light.flattening(), 1e-9);
                assertEquals(heavy.moisture() / 2, light.moisture(), 1e-9);
                assertEquals(heavy.breakUp() / 2, light.breakUp(), 1e-9);
            }
        }
    }

    @Test
    void aLighterRollingDoesNotUndoAFreshHeavyOne() {
        RollerEffect both = effect(CRACKED, 365, rolled(360, Roller.HEAVY), rolled(365, Roller.LIGHT));

        assertEquals(Roller.HEAVY, both.latest());
        assertEquals(0.75, both.flattening(), 1e-9);
        assertEquals(Roller.LIGHT, effect(CRACKED, 376, rolled(360, Roller.HEAVY), rolled(376, Roller.LIGHT)).latest());
    }

    @Test
    void breakUpAddsUpToALimit() {
        Rolled[] many = new Rolled[6];
        for (int i = 0; i < many.length; i++) {
            many[i] = rolled(400 + i, Roller.HEAVY);
        }
        assertEquals(2, effect(CRACKED, 449, many).breakUp());
    }

    @Test
    void ratingsStayInRange() {
        PitchAttributes most = new PitchAttributes(100, 100, 100);
        assertEquals(most, new RollerEffect(Roller.NONE, 0, 0, 2).apply(most));
        assertEquals(100, new RollerEffect(Roller.HEAVY, 1, 1, 0).apply(most).seamMovement());
    }

    @Test
    void whatToExpectIsWhatARollingComesTo() {
        RollerEffect expected = RollerEffect.expected(Roller.HEAVY, CRACKED, 0.8);
        assertEquals(1, expected.flattening());
        assertEquals(effect(CRACKED, 400, rolled(360, Roller.HEAVY)).breakUp(), expected.breakUp(), 1e-9);
        assertSame(RollerEffect.NONE, RollerEffect.expected(Roller.NONE, CRACKED, 0.8));
    }

    @Test
    void aRollingIsWithinItsMatch() {
        assertThrows(IllegalArgumentException.class, () -> new Rolled(-1, 0, Roller.HEAVY));
        assertThrows(IllegalArgumentException.class, () -> new Rolled(5, 4, Roller.HEAVY));
        assertThrows(NullPointerException.class, () -> new Rolled(0, 0, null));
    }
}
