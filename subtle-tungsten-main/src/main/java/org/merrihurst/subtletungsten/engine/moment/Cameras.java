package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraShot;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Stroke;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * How a moment is filmed: live from behind the bowler's arm, then wherever the ball goes, for a wicket or a stroke worth
 * seeing again in slow motion from another angle, and last of all whatever there is to celebrate, or the batter the
 * ball has hurt.
 */
final class Cameras {

    /** How much of the run-up is shown, so that a fast bowler's long one doesn't make the moment long. */
    private static final int RUN_UP_SHOWN_MS = 800;

    /** How long after the bat the live camera stays behind the arm before cutting to where the ball has gone. */
    private static final int CUT_AFTER_MS = 150;
    /** How long a run out's replay goes on after the wicket is broken, before the batter short of it gets there. */
    private static final int RUN_OUT_SEEN_AFTER_MS = 120;

    /** How much of a stroke worth seeing again is replayed, before the bat meets the ball and after. */
    private static final int STROKE_SEEN_BEFORE_MS = 350;
    private static final int STROKE_SEEN_AFTER_MS = 350;

    /** The longest the batters' running is watched without a cut, and how much of each end of it is kept. */
    private static final int LONGEST_RUNNING_MS = 4_500;
    private static final int RUNNING_STARTS_MS = 1_500;
    private static final int RUNNING_ENDS_MS = 2_400;

    /** How long before a throw at the stumps the picture has to be back, to see the fielder with the ball. */
    private static final int BEFORE_THROW_MS = 400;

    /** How far into a celebration the live camera stays before the replay, or the cut to the celebration itself. */
    private static final int INTO_PARTY_MS = 500;

    /** How long after a batter gives in to a blow the live camera stays, and how much of the blow is seen again. */
    private static final int INTO_HURT_MS = 600;
    private static final int BLOW_SEEN_BEFORE_MS = 350;
    private static final int BLOW_SEEN_AFTER_MS = 300;

    /**
     * How long before an umpire's finger the picture cuts to them, which keeps the answer back a moment as television
     * does, and how long it stays, to see it go up.
     */
    private static final int BEFORE_FINGER_MS = 300;
    private static final int FINGER_SEEN_MS = 550;

    /** How long before a boundary is signalled the picture leaves the ball for the umpire. */
    private static final int BEFORE_SIGNAL_MS = 100;

    /** How long a review's verdict is watched before the picture goes to those it pleased. */
    private static final int VERDICT_SEEN_MS = 900;

    /** A shot isn't cut into so as to leave less of it than this, which would only be a flicker. */
    private static final int SHORTEST_SHOT_MS = 500;

    /**
     * The longest a moment takes to watch, which {@link #shorten} holds it to, and a review, which has a second look and
     * a verdict as well. A review is as long as its fixed parts make it, so the tests hold it to its bound.
     */
    static final int LONGEST_MS = 9_000;
    static final int LONGEST_REVIEW_MS = 12_000;

    /** The most of an edge's replay, in the script's time: one that carries a long way is picked up on its way. */
    private static final int LONGEST_EDGE_AGAIN_MS = 1_000;

    /**
     * What a moment that would be too long gives up, in this order, until it isn't, in the script's time: how far into
     * the celebration the picture comes back from a replay, how much of the batters setting off, how much of what
     * follows the event before the replay, how much of the run-up, and how much of what leads up to the event in the
     * replay.
     */
    private static final int CELEBRATION_SPARE_MS = 900;
    private static final int SETTING_OFF_SPARE_MS = 900;
    private static final int AFTERMATH_SPARE_MS = 250;
    private static final int RUN_UP_SPARE_MS = 500;
    private static final int REPLAY_SPARE_MS = 200;

    private static final double SLOW_MOTION = 0.3;

    private Cameras() {
    }

    /**
     * The shots of a ball that hurt nobody.
     */
    static List<CameraShot> shots(Scene scene, Flight flight, boolean shotWentSomewhere, Optional<Party> party) {
        return shots(scene, flight, shotWentSomewhere, party, Optional.empty());
    }

    /**
     * @param hurt the blow that hurt the batter, if the ball did, which has no celebration
     */
    static List<CameraShot> shots(Scene scene, Flight flight, boolean shotWentSomewhere, Optional<Party> party,
                                  Optional<Hurt> hurt) {
        Flight.Timeline timeline = flight.timeline();
        int start = Math.max(0, timeline.releaseMs() - RUN_UP_SHOWN_MS);
        // The live cameras leave off as the celebration starts, and it gets a shot of its own after any replay. So
        // does a batter who has been hurt
        int end = party.map(p -> p.atMs() + INTO_PARTY_MS)
                .orElse(hurt.map(h -> h.downMs() + INTO_HURT_MS).orElse(timeline.endMs()));
        int cut = timeline.batMs() + CUT_AFTER_MS;
        int event = timeline.eventMs();
        // A replay starts as the ball pitches, or for a ball on the full a little before it arrives
        int before = (timeline.pitched() ? timeline.pitchMs() : timeline.batMs() - 250) - 100;
        List<CameraShot> shots = new ArrayList<>();
        switch (scene) {
            case Scene.Bowled _, Scene.HitWicket _ -> {
                shots.add(live(CameraKind.BEHIND_ARM, start, end));
                shots.add(replay(CameraKind.STUMP, before, event + 400));
            }
            // The blow is shown again below, as any that hurts the batter is
            case Scene.Struck _ -> shots.add(live(CameraKind.BEHIND_ARM, start, end));
            case Scene.Lbw _ -> {
                shots.add(live(CameraKind.BEHIND_ARM, start, end));
                shots.add(replay(CameraKind.SIDE_ON, before, event + 400));
            }
            case Scene.Stumped _ -> {
                shots.add(live(CameraKind.BEHIND_ARM, start, end));
                shots.add(replay(CameraKind.SIDE_ON, before, event + 350));
            }
            case Scene.Caught caught -> caught(shots, caught.edge(), start, cut, before, event, end);
            // Only the chance is shown again, not the ball that made it
            case Scene.Dropped dropped ->
                    caught(shots, dropped.edge(), start, cut, Math.max(before, event - 600), event, end);
            case Scene.RunOut _ -> {
                shots.add(live(CameraKind.BEHIND_ARM, start, cut));
                // However many runs came first, the throw is seen from the hand to the stumps
                running(shots, cut, flight.relay().throwMs() - BEFORE_THROW_MS, end);
                // Side on to the crease the batter didn't reach, and no further, as running on they soon reach it
                shots.add(replay(CameraKind.SIDE_ON, Math.max(cut, event - 500), event + RUN_OUT_SEEN_AFTER_MS));
            }
            case Scene.Boundary boundary -> {
                shots.add(live(CameraKind.BEHIND_ARM, start, cut));
                CameraKind away = boundary.six() ? CameraKind.FOLLOW_BALL : CameraKind.WIDE;
                // With something to celebrate, that is what the time is spent on, and not the umpire or another look.
                // Nor is it with a batter hurt
                if (party.isPresent() || hurt.isPresent()) {
                    shots.add(live(away, cut, end));
                } else {
                    int signal = event + Cues.BOUNDARY_SIGNALLED_MS - BEFORE_SIGNAL_MS;
                    shots.add(live(away, cut, signal));
                    shots.add(live(CameraKind.UMPIRE, signal, end));
                }
                if (party.isEmpty() && hurt.isEmpty() && (boundary.six() || unorthodox(flight.stroke()))) {
                    int bat = timeline.batMs();
                    shots.add(replay(CameraKind.STUMP, Math.max(before, bat - STROKE_SEEN_BEFORE_MS),
                            bat + STROKE_SEEN_AFTER_MS));
                }
            }
            case Scene.Played _ -> {
                if (shotWentSomewhere) {
                    shots.add(live(CameraKind.BEHIND_ARM, start, cut));
                    running(shots, cut, end - RUNNING_ENDS_MS, end);
                } else {
                    shots.add(live(CameraKind.BEHIND_ARM, start, end));
                }
            }
            // The review films the rest
            case Scene.Pad _ -> shots.add(live(CameraKind.BEHIND_ARM, start, end));
        }
        int finger = Cues.fingerMs(scene, timeline);
        if (finger >= 0) {
            decided(shots, finger);
        }
        party.ifPresent(p -> shots.add(live(CameraKind.CELEBRATION, end, p.endMs())));
        hurt.ifPresent(h -> {
            int bat = timeline.batMs();
            shots.add(replay(CameraKind.SIDE_ON, Math.max(before, bat - BLOW_SEEN_BEFORE_MS),
                    bat + BLOW_SEEN_AFTER_MS));
            shots.add(live(CameraKind.STRIKER, end, h.endMs()));
        });
        shorten(shots);
        return List.copyOf(shots);
    }

    /**
     * @return whether it's one of the strokes that aren't in the coaching book, which are worth a second look whatever
     * they brought
     */
    private static boolean unorthodox(Stroke stroke) {
        return switch (stroke) {
            case RAMP, REVERSE_SWEEP, SWITCH_HIT -> true;
            case FORWARD, BACK, DRIVE, CUT, PULL, SWEEP, LOFT, LEAVE, MISS, PADDED, FLINCH -> false;
        };
    }

    /**
     * Cuts from the live shot an umpire gives a decision in to the umpire, and back once it's given. That takes no
     * longer to watch, as it's the same time seen from somewhere else.
     */
    private static void decided(List<CameraShot> shots, int fingerMs) {
        for (int i = 0; i < shots.size(); i++) {
            CameraShot shot = shots.get(i);
            if (shot.replay() || shot.fromMs() >= fingerMs || shot.toMs() <= fingerMs) {
                continue;
            }
            // A shot that has only just started is the umpire's from the start
            int from = fingerMs - BEFORE_FINGER_MS;
            boolean led = from - shot.fromMs() >= SHORTEST_SHOT_MS;
            int to = fingerMs + FINGER_SEEN_MS;
            boolean goesBack = shot.toMs() - to >= SHORTEST_SHOT_MS;
            List<CameraShot> cut = new ArrayList<>();
            if (led) {
                cut.add(live(shot.kind(), shot.fromMs(), from));
            }
            cut.add(live(CameraKind.UMPIRE, led ? from : shot.fromMs(), goesBack ? to : shot.toMs()));
            if (goesBack) {
                cut.add(live(shot.kind(), to, shot.toMs()));
            }
            shots.remove(i);
            shots.addAll(i, cut);
            return;
        }
    }

    private static void caught(List<CameraShot> shots, boolean edge, int start, int cut, int before, int event,
                               int end) {
        if (edge) {
            shots.add(live(CameraKind.BEHIND_ARM, start, end));
            shots.add(edgeAgain(before, event));
        } else {
            shots.add(live(CameraKind.BEHIND_ARM, start, cut));
            shots.add(live(CameraKind.WIDE, cut, end));
            shots.add(replay(CameraKind.CATCH, Math.max(cut, event - 500), event + 250));
        }
    }

    /**
     * An edge again from side on, from as the ball pitches unless it carries so far that this would be slow to watch.
     */
    private static CameraShot edgeAgain(int before, int event) {
        int to = event + 300;
        return replay(CameraKind.SIDE_ON, Math.max(before, to - LONGEST_EDGE_AGAIN_MS), to);
    }

    /**
     * Cuts a moment down to the longest one may be. Most are well inside it: it's a wicket that ends the match, a long
     * throw or a catch on the rope that isn't. It takes first what is missed least, and stops at what each part can spare.
     */
    private static void shorten(List<CameraShot> shots) {
        int again = 0;
        while (again < shots.size() && !shots.get(again).replay()) {
            again++;
        }
        boolean replayed = again < shots.size();
        // Coming back from a replay, nobody can tell that the celebration has gone on without them, or that those
        // coming over to a batter who is hurt have
        CameraKind last = shots.getLast().kind();
        if (replayed && (last == CameraKind.CELEBRATION || last == CameraKind.STRIKER)) {
            trim(shots, shots.size() - 1, CELEBRATION_SPARE_MS, true);
        }
        for (int i = 1; i < shots.size(); i++) {
            if (shots.get(i - 1).kind() == CameraKind.WIDE && shots.get(i).kind() == CameraKind.WIDE) {
                trim(shots, i - 1, SETTING_OFF_SPARE_MS, false);
            }
        }
        if (replayed) {
            trim(shots, again - 1, AFTERMATH_SPARE_MS, false);
        }
        trim(shots, 0, RUN_UP_SPARE_MS, true);
        if (replayed) {
            trim(shots, again, REPLAY_SPARE_MS, true);
        }
    }

    /**
     * Takes what the moment is too long by off one end of a shot, but no more than the shot can spare.
     */
    private static void trim(List<CameraShot> shots, int i, int spareMs, boolean start) {
        CameraShot shot = shots.get(i);
        int over = (int) Math.ceil((watchedMs(shots) - LONGEST_MS) * shot.rate());
        int off = Math.clamp(over, 0, spareMs);
        shots.set(i, new CameraShot(shot.kind(), start ? shot.fromMs() + off : shot.fromMs(),
                start ? shot.toMs() : shot.toMs() - off, shot.rate(), shot.replay()));
    }

    /**
     * The ball in the field, from on high. Two or three runs take longer than a moment has, so the middle of them is
     * cut out.
     *
     * @param resume when the picture comes back, if any of it is cut out
     */
    private static void running(List<CameraShot> shots, int from, int resume, int to) {
        if (to - from <= LONGEST_RUNNING_MS || resume <= from + RUNNING_STARTS_MS) {
            shots.add(live(CameraKind.WIDE, from, to));
        } else {
            shots.add(live(CameraKind.WIDE, from, from + RUNNING_STARTS_MS));
            shots.add(live(CameraKind.WIDE, resume, to));
        }
    }

    /**
     * A reviewed ball whose second look is from side on: live until the review is asked for, then the ball again in
     * slow motion, then the umpire's verdict and whoever it pleased.
     *
     * @param answerMs  when the umpire first gave it out or turned it down
     * @param liveEndMs when the picture leaves the middle for the replay, which is where it comes back to
     * @param verdictMs when the umpire gives the verdict
     */
    static List<CameraShot> review(Flight.Timeline timeline, int answerMs, int liveEndMs, int verdictMs, int endMs) {
        int before = (timeline.pitched() ? timeline.pitchMs() : timeline.batMs() - 250) - 100;
        return review(timeline, answerMs, liveEndMs, verdictMs, endMs, edgeAgain(before, timeline.eventMs()));
    }

    /**
     * A reviewed LBW whose second look is ball-tracking, over the span given.
     */
    static List<CameraShot> tracked(Flight.Timeline timeline, int answerMs, int liveEndMs, int verdictMs, int endMs,
                                    int trackingFromMs, int trackingToMs) {
        return review(timeline, answerMs, liveEndMs, verdictMs, endMs,
                replay(CameraKind.TRACKING, trackingFromMs, trackingToMs));
    }

    private static List<CameraShot> review(Flight.Timeline timeline, int answerMs, int liveEndMs, int verdictMs,
                                           int endMs, CameraShot again) {
        int start = Math.max(0, timeline.releaseMs() - RUN_UP_SHOWN_MS);
        List<CameraShot> shots = new ArrayList<>();
        shots.add(live(CameraKind.BEHIND_ARM, start, liveEndMs));
        decided(shots, answerMs);
        shots.add(again);
        int seen = verdictMs + VERDICT_SEEN_MS;
        shots.add(live(CameraKind.UMPIRE, liveEndMs, seen));
        shots.add(live(CameraKind.CELEBRATION, seen, endMs));
        return List.copyOf(shots);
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
