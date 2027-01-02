package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Signal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The timed events of a moment, which the page hangs poses, sounds and the stumps' flight off.
 */
final class Cues {

    /** How long after the ball is done with an umpire gives each kind of dismissal that's theirs to give. */
    private static final int LBW_GIVEN_MS = 1_300;
    private static final int STUMPING_GIVEN_MS = 1_100;
    private static final int RUN_OUT_GIVEN_MS = 800;

    /** How long after the ball is let go a no-ball is called, and after a boundary reaches the rope it's signalled. */
    private static final int NO_BALL_CALLED_MS = 200;
    static final int BOUNDARY_SIGNALLED_MS = 500;

    private Cues() {
    }

    /**
     * @return when the fielders celebrate the scene's wicket, or -1 if it isn't one
     */
    static int wicketCelebratedMs(Scene scene, Flight.Timeline timeline) {
        int event = timeline.eventMs();
        return switch (scene) {
            case Scene.Bowled _ -> event + 600;
            // Once it has been given
            case Scene.Lbw _ -> event + 1_500;
            case Scene.Caught _ -> event + 500;
            case Scene.Stumped stumped -> stumped.taken() ? event + 1_300 : -1;
            case Scene.RunOut _ -> event + 1_000;
            case Scene.HitWicket _ -> event + 700;
            case Scene.Boundary _, Scene.Played _, Scene.Dropped _, Scene.Pad _, Scene.Struck _ -> -1;
        };
    }

    /**
     * @return when an umpire gives the scene's wicket, or -1 if it's one nobody has to be asked about, or isn't one
     */
    static int fingerMs(Scene scene, Flight.Timeline timeline) {
        int event = timeline.eventMs();
        return switch (scene) {
            case Scene.Lbw _ -> event + LBW_GIVEN_MS;
            case Scene.Stumped stumped -> stumped.taken() ? event + STUMPING_GIVEN_MS : -1;
            case Scene.RunOut _ -> event + RUN_OUT_GIVEN_MS;
            case Scene.Bowled _, Scene.Caught _, Scene.HitWicket _, Scene.Boundary _, Scene.Played _, Scene.Dropped _,
                 Scene.Pad _, Scene.Struck _ -> -1;
        };
    }

    /**
     * @return when a batter is told they're out, by the ball or by an umpire's finger, or -1 if nobody is
     */
    static int batterToldMs(Scene scene, Flight.Timeline timeline) {
        return switch (scene) {
            case Scene.Bowled _, Scene.Caught _, Scene.HitWicket _ -> timeline.eventMs();
            case Scene.Lbw _, Scene.Stumped _, Scene.RunOut _ -> fingerMs(scene, timeline);
            case Scene.Boundary _, Scene.Played _, Scene.Dropped _, Scene.Pad _, Scene.Struck _ -> -1;
        };
    }

    /**
     * @param party  what the moment goes on to celebrate, if anything
     * @param noBall whether the ball was a no-ball
     * @param hurt   the blow that hurt the batter, if the ball did
     * @return the cues in time order
     */
    static List<Cue> of(Scene scene, Flight flight, Optional<Party> party, boolean noBall, Optional<Hurt> hurt) {
        Flight.Timeline timeline = flight.timeline();
        List<Cue> cues = new ArrayList<>();
        cues.add(cue(timeline.releaseMs(), CueKind.RELEASE));
        if (noBall) {
            cues.add(new Cue(timeline.releaseMs() + NO_BALL_CALLED_MS, CueKind.NO_BALL, Cast.UMPIRE, null));
        }
        if (timeline.pitched()) {
            cues.add(cue(timeline.pitchMs(), CueKind.PITCH));
        }
        cues.add(new Cue(timeline.batMs(), CueKind.BAT, null, flight.stroke().name()));
        hurt.ifPresent(blow -> {
            cues.add(new Cue(timeline.batMs(), CueKind.BLOW, Cast.STRIKER, blow.blow().name()));
            cues.add(new Cue(blow.downMs(), CueKind.HURT, Cast.STRIKER, null));
        });
        int event = timeline.eventMs();
        switch (scene) {
            case Scene.Bowled _ -> cues.add(cue(event, CueKind.STUMPS));
            case Scene.Lbw _ -> {
                cues.add(cue(event + 150, CueKind.APPEAL));
                cues.add(new Cue(fingerMs(scene, timeline), CueKind.FINGER, Cast.UMPIRE, null));
            }
            case Scene.Caught caught -> cues.add(new Cue(event, CueKind.CATCH, caught.catcher(), null));
            case Scene.Dropped dropped -> cues.add(new Cue(event, CueKind.DROP, dropped.catcher(), null));
            case Scene.Stumped stumped -> {
                if (stumped.taken()) {
                    cues.add(new Cue(event, CueKind.STUMPS, Cast.KEEPER, null));
                    cues.add(cue(event + 100, CueKind.APPEAL));
                    // A stumping is the square-leg umpire's to give
                    cues.add(new Cue(fingerMs(scene, timeline), CueKind.FINGER, Cast.SQUARE_LEG_UMPIRE, null));
                } else {
                    cues.add(new Cue(event, CueKind.DROP, Cast.KEEPER, null));
                }
            }
            case Scene.RunOut runOut -> {
                cues.add(new Cue(flight.relay().gatherMs(), CueKind.GATHER, runOut.fielder(), null));
                cues.add(new Cue(flight.relay().throwMs(), CueKind.THROW, runOut.fielder(), null));
                cues.add(new Cue(event, CueKind.STUMPS, runOut.breaker(), null));
                cues.add(cue(event + 100, CueKind.APPEAL));
                // Each umpire gives the run outs at their own end
                cues.add(new Cue(fingerMs(scene, timeline), CueKind.FINGER,
                        runOut.strikersEnd() ? Cast.SQUARE_LEG_UMPIRE : Cast.UMPIRE, null));
            }
            case Scene.HitWicket _ -> cues.add(new Cue(event, CueKind.STUMPS, Cast.STRIKER, null));
            case Scene.Boundary boundary -> {
                cues.add(cue(event, CueKind.ROPE));
                cues.add(new Cue(event + BOUNDARY_SIGNALLED_MS, CueKind.SIGNAL, Cast.UMPIRE,
                        (boundary.six() ? Signal.SIX : Signal.FOUR).name()));
            }
            case Scene.Played played -> {
                Flight.Relay relay = flight.relay();
                if (relay != null) {
                    cues.add(new Cue(relay.gatherMs(), CueKind.GATHER, played.fielder(), null));
                    if (relay.thrown()) {
                        cues.add(new Cue(relay.throwMs(), CueKind.THROW, played.fielder(), null));
                        // The throw is the last of the ball's path, and the keeper has it from there, or it would be
                        // left in the air when they go anywhere
                        cues.add(new Cue(flight.path().toMs(), CueKind.TAKE, Cast.KEEPER, null));
                    }
                }
            }
            case Scene.Pad _, Scene.Struck _ -> {
                // Nothing happens that the page has to mark, or what does is the review's to add, or the blow's
            }
        }
        int celebrated = wicketCelebratedMs(scene, timeline);
        if (party.isPresent()) {
            cues.add(new Cue(party.get().atMs(), CueKind.CELEBRATE, party.get().actor(), party.get().detail()));
        } else if (celebrated >= 0) {
            cues.add(cue(celebrated, CueKind.CELEBRATE));
        }
        // The sort is stable, so cues at the same time stay in the order they were told in
        cues.sort(Comparator.comparingInt(Cue::t));
        return cues;
    }

    /**
     * @return the cues with another among them, if there is one, in time order
     */
    static List<Cue> with(List<Cue> cues, Optional<Cue> another) {
        List<Cue> all = new ArrayList<>(cues);
        another.ifPresent(all::add);
        all.sort(Comparator.comparingInt(Cue::t));
        return all;
    }

    private static Cue cue(int ms, CueKind kind) {
        return new Cue(ms, kind, null, null);
    }
}
