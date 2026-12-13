package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Stroke;

import java.util.ArrayList;
import java.util.List;

/**
 * The timed events of a moment, which the page hangs poses, sounds and the stumps' flight off.
 */
final class Cues {

    private Cues() {
    }

    /**
     * @return the cues in time order
     */
    static List<Cue> of(Scene scene, Flight.Timeline timeline, Stroke stroke) {
        List<Cue> cues = new ArrayList<>();
        cues.add(cue(timeline.releaseMs(), CueKind.RELEASE));
        if (timeline.pitched()) {
            cues.add(cue(timeline.pitchMs(), CueKind.PITCH));
        }
        cues.add(new Cue(timeline.batMs(), CueKind.BAT, null, stroke.name()));
        int event = timeline.eventMs();
        switch (scene) {
            case Scene.Bowled _ -> {
                cues.add(cue(event, CueKind.STUMPS));
                cues.add(cue(event + 600, CueKind.CELEBRATE));
            }
            case Scene.Lbw _ -> {
                cues.add(cue(event + 150, CueKind.APPEAL));
                // The umpire takes their time
                cues.add(new Cue(event + 1_300, CueKind.FINGER, Cast.UMPIRE, null));
                cues.add(cue(event + 1_500, CueKind.CELEBRATE));
            }
            case Scene.Caught caught -> {
                cues.add(new Cue(event, CueKind.CATCH, caught.catcher(), null));
                cues.add(cue(event + 500, CueKind.CELEBRATE));
            }
            case Scene.Boundary _ -> cues.add(cue(event, CueKind.ROPE));
            case Scene.Played _, Scene.Pad _ -> {
                // Nothing happens that the page has to mark, or what does is the review's to add
            }
        }
        return cues;
    }

    private static Cue cue(int ms, CueKind kind) {
        return new Cue(ms, kind, null, null);
    }
}
