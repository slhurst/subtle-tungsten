package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class TrajectoryTest {

    private static final PitchSpot GOOD_LENGTH = new PitchSpot(7, -15);

    @Test
    void everyPartIsNeeded() {
        assertThrows(NullPointerException.class,
                () -> new Trajectory(null, GOOD_LENGTH, GOOD_LENGTH, 0, 0, Bounce.TRUE));
        assertThrows(NullPointerException.class,
                () -> new Trajectory(Angle.OVER_THE_WICKET, null, GOOD_LENGTH, 0, 0, Bounce.TRUE));
        assertThrows(NullPointerException.class,
                () -> new Trajectory(Angle.OVER_THE_WICKET, GOOD_LENGTH, null, 0, 0, Bounce.TRUE));
        assertThrows(NullPointerException.class,
                () -> new Trajectory(Angle.OVER_THE_WICKET, GOOD_LENGTH, GOOD_LENGTH, 0, 0, null));
    }

    @Test
    void movementMustBeFinite() {
        assertThrows(IllegalArgumentException.class,
                () -> new Trajectory(Angle.OVER_THE_WICKET, GOOD_LENGTH, GOOD_LENGTH, Double.NaN, 0, Bounce.TRUE));
        assertThrows(IllegalArgumentException.class, () -> new Trajectory(Angle.ROUND_THE_WICKET, GOOD_LENGTH,
                GOOD_LENGTH, 0, Double.NEGATIVE_INFINITY, Bounce.KEPT_LOW));
    }
}
