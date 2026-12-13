package org.merrihurst.subtletungsten.model.ground;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BoundaryTest {

    @Test
    void aRoundGroundIsTheSameDistanceEveryWay() {
        Boundary round = Boundary.round(64);

        for (double bearing = -360; bearing <= 720; bearing += 7.5) {
            assertEquals(64, round.distanceTowards(bearing), 1e-9, "bearing " + bearing);
        }
        assertEquals(64, round.meanM(), 1e-9);
    }

    @Test
    void theDistanceBetweenTwoBearingsIsInterpolated() {
        List<Double> radii = new ArrayList<>(Collections.nCopies(Boundary.BEARINGS, 70.0));
        radii.set(1, 60.0);
        Boundary boundary = new Boundary(radii);

        assertEquals(70, boundary.distanceTowards(0), 1e-9);
        assertEquals(60, boundary.distanceTowards(22.5), 1e-9);
        assertEquals(65, boundary.distanceTowards(11.25), 1e-9);
    }

    @Test
    void bearingsGoRoundTheCircle() {
        List<Double> radii = new ArrayList<>(Collections.nCopies(Boundary.BEARINGS, 70.0));
        radii.set(Boundary.BEARINGS - 1, 60.0);
        Boundary boundary = new Boundary(radii);

        assertEquals(60, boundary.distanceTowards(-22.5), 1e-9);
        assertEquals(60, boundary.distanceTowards(337.5), 1e-9);
        assertEquals(65, boundary.distanceTowards(348.75), 1e-9);
        assertEquals(70, boundary.distanceTowards(360), 1e-9);
    }

    @Test
    void theReferenceGroundIsRound() {
        assertEquals(Boundary.round(Boundary.REFERENCE_M), Boundary.REFERENCE);
    }

    @Test
    void aBoundaryHasARadiusOnEveryBearing() {
        assertThrows(IllegalArgumentException.class, () -> new Boundary(List.of(70.0, 70.0)));
    }

    @Test
    void aRadiusIsAPositiveDistance() {
        assertThrows(IllegalArgumentException.class, () -> Boundary.round(0));
        assertThrows(IllegalArgumentException.class, () -> Boundary.round(-5));
        assertThrows(IllegalArgumentException.class, () -> Boundary.round(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> Boundary.round(Double.POSITIVE_INFINITY));
    }

    @Test
    void aShapedGroundWithEqualSidesAndNoOffsetIsRound() {
        assertEquals(Boundary.round(70), Boundary.shaped(70, 70, 0));
        assertTrue(Boundary.shaped(70, 70, 0).circular());
    }

    @Test
    void aShapedGroundIsItsStraightDistanceStraightAndItsSquareDistanceSquare() {
        Boundary shaped = Boundary.shaped(74, 66, 4);
        assertFalse(shaped.circular());
        assertEquals(74, shaped.distanceTowards(0), 1e-9);
        assertEquals(74, shaped.distanceTowards(180), 1e-9);
        // The offset takes half from one side and gives it to the other, so the two differ by all of it
        assertEquals(64, shaped.distanceTowards(90), 1e-9);
        assertEquals(68, shaped.distanceTowards(270), 1e-9);
        assertEquals(Boundary.BEARINGS, shaped.radiiM().size());
    }

    @Test
    void aRopeThatCantBeIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Boundary.shaped(0, 66, 0));
        assertThrows(IllegalArgumentException.class, () -> Boundary.shaped(70, 66, -2));
        assertThrows(IllegalArgumentException.class, () -> Boundary.shaped(70, 4, 8));
    }
}
