package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.PitchAttributes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchSurfaceTest {

    private static final PitchSpot SPOT = new PitchSpot(6, 0);
    private static final PitchArea AREA = new PitchArea(SPOT, 1, 20);

    @Test
    void aBalancedPitchWearsAsPitchesAlwaysHave() {
        for (double progress : new double[]{0, 0.3, 0.7, 1}) {
            assertEquals(PitchAttributes.at(progress, 5), PitchType.BALANCED.at(progress, 5));
            assertEquals(PitchAttributes.at(progress), PitchSurface.NEUTRAL.at(End.A, SPOT, progress));
        }
    }

    @Test
    void typesFavourDifferentBowlers() {
        PitchAttributes balanced = PitchType.BALANCED.at(0.5, 1);
        assertTrue(PitchType.GREEN_SEAMER.at(0.5, 1).seamMovement() > balanced.seamMovement());
        assertTrue(PitchType.DUSTBOWL.at(0.5, 1).spin() > balanced.spin());
        assertTrue(PitchType.ROAD.at(0.5, 1).unevenBounce() < balanced.unevenBounce());
    }

    @Test
    void aFeatureOnlyCountsUnderItAtItsOwnEnd() {
        PitchFeature low = new PitchFeature.LowPatch(End.A, AREA);
        PitchSurface surface = new PitchSurface(PitchType.BALANCED, List.of(low));
        PitchAttributes whole = PitchAttributes.at(0.5);

        assertEquals(List.of(low), surface.featuresAt(End.A, SPOT.plus(0.5, -10)));
        assertTrue(surface.at(End.A, SPOT, 0.5).unevenBounce() > whole.unevenBounce());
        assertEquals(whole, surface.at(End.B, SPOT, 0.5));
        assertEquals(whole, surface.at(End.A, SPOT.plus(0.6, 0), 0.5));
        assertEquals(whole, surface.at(End.A, SPOT.plus(0, 11), 0.5));
    }

    @Test
    void cracksOpenAsTheMatchGoesOn() {
        PitchFeature crack = new PitchFeature.Crack(End.A, AREA);

        assertEquals(PitchAttributes.FRESH, crack.affect(PitchAttributes.FRESH, 0));
        assertTrue(crack.affect(PitchAttributes.WORN, 1).seamMovement() > PitchAttributes.WORN.seamMovement());
        assertEquals(new PitchAttributes(100, 100, 100), crack.affect(new PitchAttributes(95, 95, 95), 1));
    }

    @Test
    void patchesDifferInWhichWayTheyBounce() {
        assertEquals(Bounce.TRUE, new PitchFeature.Crack(End.A, AREA).bounceBias());
        assertEquals(Bounce.KEPT_LOW, new PitchFeature.LowPatch(End.A, AREA).bounceBias());
        PitchFeature high = new PitchFeature.HighSpot(End.A, AREA);
        assertEquals(Bounce.STEEP, high.bounceBias());
        assertEquals(100, high.affect(new PitchAttributes(0, 90, 0), 1).unevenBounce());
    }

    @Test
    void onlyCracksCanBeSeen() {
        PitchFeature crack = new PitchFeature.Crack(End.A, AREA);
        PitchSurface surface = new PitchSurface(PitchType.ROAD, List.of(
                new PitchFeature.LowPatch(End.A, AREA), crack, new PitchFeature.HighSpot(End.B, AREA)));

        assertEquals(new PitchSurface(PitchType.ROAD, List.of(crack)), surface.visible());
        assertEquals(PitchSurface.NEUTRAL, PitchSurface.NEUTRAL.visible());
        PitchSurface cracked = new PitchSurface(PitchType.ROAD, List.of(crack));
        assertSame(cracked, cracked.visible());
    }

    @Test
    void anAreaNeedsASize() {
        assertThrows(IllegalArgumentException.class, () -> new PitchArea(SPOT, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new PitchArea(SPOT, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new PitchArea(SPOT, Double.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> new PitchArea(SPOT, Double.POSITIVE_INFINITY, 1));
        assertThrows(IllegalArgumentException.class, () -> new PitchArea(SPOT, 1, Double.POSITIVE_INFINITY));
    }
}
