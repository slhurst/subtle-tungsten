package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LandingTest {

    @Test
    void aPitchedBallNeedsItsPathAndThePitchWhereItLanded() {
        PitchSpot spot = new PitchSpot(7, -15);
        Trajectory trajectory = new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE);
        assertThrows(NullPointerException.class, () -> new Landing.Pitched(null, PitchAttributes.MIDWAY));
        assertThrows(NullPointerException.class, () -> new Landing.Pitched(trajectory, null));
    }
}
