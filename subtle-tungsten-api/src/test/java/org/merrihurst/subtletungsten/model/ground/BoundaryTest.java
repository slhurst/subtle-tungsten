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
}
