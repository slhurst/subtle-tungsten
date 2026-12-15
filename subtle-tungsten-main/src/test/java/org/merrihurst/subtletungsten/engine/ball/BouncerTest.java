package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BouncerTest {

    private static final BowlingAttributes SEAMER = Players.named("Seamer")
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST).build().bowlingAttributes();
    private static final BowlingAttributes SPINNER = Players.named("Spinner")
            .bowling(70, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).build().bowlingAttributes();
    private static final Player BATTER = Players.named("Batter").build();

    private static Trajectory landing(double fromStumpsM) {
        PitchSpot spot = PitchSpot.forBatter(fromStumpsM, 0, BattingHand.RIGHT);
        return new Trajectory(Angle.OVER_THE_WICKET, spot, spot, 0, 0, Bounce.TRUE);
    }

    @Test
    void aBouncerIsASeamersBallPitchedShort() {
        assertTrue(Bouncer.is(landing(12), SEAMER));
        assertFalse(Bouncer.is(landing(7), SEAMER), "a good length");
        assertFalse(Bouncer.is(landing(12), SPINNER), "a long hop");
        assertFalse(Bouncer.is(null, SEAMER), "nowhere in particular");
    }

    @Test
    void theOversBouncersAreCountedFromWhereItsBallsLanded() {
        BallResult dot = new BallResult(0, false, BATTER, null);
        assertEquals(2, Bouncer.in(List.of(dot.withTrajectory(landing(12)), dot, dot.withTrajectory(landing(7)),
                dot.withTrajectory(landing(11))), SEAMER));
    }
}
