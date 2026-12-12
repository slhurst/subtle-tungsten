package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraShot;

import java.util.List;

/**
 * How a moment is filmed: live from behind the bowler's arm, then wherever the ball goes, and for a wicket again in
 * slow motion from another angle.
 */
final class Cameras {

    /** How much of the run-up is shown, so that a fast bowler's long one doesn't make the moment long. */
    private static final int RUN_UP_SHOWN_MS = 800;

    /** How long after the bat the live camera stays behind the arm before cutting to where the ball has gone. */
    private static final int CUT_AFTER_MS = 150;

    private static final double SLOW_MOTION = 0.3;

    private Cameras() {
    }

    static List<CameraShot> shots(Scene scene, Flight.Timeline timeline, boolean shotWentSomewhere) {
        int start = Math.max(0, timeline.releaseMs() - RUN_UP_SHOWN_MS);
        int end = timeline.endMs();
        int cut = timeline.batMs() + CUT_AFTER_MS;
        // A replay starts as the ball pitches, or for a ball on the full a little before it arrives
        int before = (timeline.pitched() ? timeline.pitchMs() : timeline.batMs() - 250) - 100;
        return switch (scene) {
            case Scene.Bowled _ -> List.of(live(CameraKind.BEHIND_ARM, start, end),
                    replay(CameraKind.STUMP, before, timeline.eventMs() + 400));
            case Scene.Lbw _ -> List.of(live(CameraKind.BEHIND_ARM, start, end),
                    replay(CameraKind.SIDE_ON, before, timeline.eventMs() + 400));
            case Scene.Caught caught when caught.edge() -> List.of(live(CameraKind.BEHIND_ARM, start, end),
                    replay(CameraKind.SIDE_ON, before, timeline.eventMs() + 300));
            case Scene.Caught _ -> List.of(live(CameraKind.BEHIND_ARM, start, cut), live(CameraKind.WIDE, cut, end),
                    replay(CameraKind.FOLLOW_BALL, Math.max(cut, timeline.eventMs() - 500), timeline.eventMs() + 250));
            case Scene.Boundary boundary -> List.of(live(CameraKind.BEHIND_ARM, start, cut),
                    live(boundary.six() ? CameraKind.FOLLOW_BALL : CameraKind.WIDE, cut, end));
            case Scene.Played _ -> shotWentSomewhere
                    ? List.of(live(CameraKind.BEHIND_ARM, start, cut), live(CameraKind.WIDE, cut, end))
                    : List.of(live(CameraKind.BEHIND_ARM, start, end));
        };
    }

    private static CameraShot live(CameraKind kind, int fromMs, int toMs) {
        return new CameraShot(kind, fromMs, toMs, 1, false);
    }

    private static CameraShot replay(CameraKind kind, int fromMs, int toMs) {
        return new CameraShot(kind, fromMs, toMs, SLOW_MOTION, true);
    }

    /**
     * @return how long the shots take to watch, in milliseconds
     */
    static int watchedMs(List<CameraShot> shots) {
        return (int) Math.round(shots.stream().mapToDouble(shot -> (shot.toMs() - shot.fromMs()) / shot.rate()).sum());
    }
}
