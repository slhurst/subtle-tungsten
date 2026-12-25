package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class ShotZonesTest {

    private static Trajectory landingAt(double fromStumpsM, double offsideCm) {
        PitchSpot spot = new PitchSpot(fromStumpsM, offsideCm);
        return new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE);
    }

    @Test
    void theWeightsAreTheCallersToChange() {
        for (Trajectory trajectory : new Trajectory[]{null, landingAt(7, 0), landingAt(11, 40)}) {
            int[] shots = ShotZones.shots(trajectory, BattingHand.RIGHT, 85);
            int[] sixes = ShotZones.sixes(trajectory, BattingHand.RIGHT, 85);
            int[] shotsAsGiven = shots.clone();
            int[] sixesAsGiven = sixes.clone();
            shots[0] = -1;
            sixes[0] = -1;

            assertNotSame(shots, ShotZones.shots(trajectory, BattingHand.RIGHT, 85));
            assertArrayEquals(shotsAsGiven, ShotZones.shots(trajectory, BattingHand.RIGHT, 85));
            assertArrayEquals(sixesAsGiven, ShotZones.sixes(trajectory, BattingHand.RIGHT, 85));
        }
    }

    @Test
    void aBallGoesWhereItsLineAndLengthSendIt() {
        int[] usual = ShotZones.shots(null, null, 0);
        int[] good = ShotZones.shots(landingAt(7, 0), BattingHand.RIGHT, 85);
        int[] wide = ShotZones.shots(landingAt(7, 40), BattingHand.RIGHT, 85);
        int[] shortBall = ShotZones.shots(landingAt(12, 0), BattingHand.RIGHT, 85);

        for (int i = 0; i < usual.length; i++) {
            // Each is the usual weight times its line's and its length's
            assertEquals(0, good[i] % usual[i], "zone " + i);
        }
        assertFalse(Arrays.equals(good, wide));
        assertFalse(Arrays.equals(good, shortBall));
    }
}
