package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraShot;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Signal;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Tracking;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Verdict;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What a review adds to a ball's script. The ball is played as it was, with the appeal and what the umpire gave; then
 * the side the decision went against asks for the review, the ball is looked at again, and the umpire gives the
 * verdict. An LBW is looked at with ball-tracking, when a {@link BallTracking} can be found for it, and anything else
 * from side on in slow motion.
 *
 * @param appeal   the appeal, which was reviewed
 * @param tracked  the ball-tracking, or {@code null} if it's a catch behind or no tracking fits
 */
record Reviewing(Appeal appeal, BallTracking tracked) {

    private static final int APPEAL_AFTER_MS = 150;

    /** The umpire takes their time. */
    private static final int DECISION_AFTER_MS = 1_100;
    private static final int REVIEW_AFTER_MS = 1_800;
    private static final int LIVE_FOR_MS = 2_700;

    /** How long after the picture comes back from the replay the umpire signals. */
    private static final int VERDICT_AFTER_MS = 350;
    private static final int CELEBRATE_AFTER_MS = 450;
    private static final int TAIL_MS = 1_800;

    /** How long the ball-tracking picture is held once the ball has got to the stumps, in the script's time. */
    private static final int TRACKING_HELD_MS = 500;

    /** How long before the ball pitches, or for a full toss arrives, the ball-tracking picture starts moving. */
    private static final int TRACKING_FROM_MS = 350;

    /**
     * What the review makes of a script.
     *
     * @param tracking {@code null} without ball-tracking
     */
    record Staged(List<Cue> cues, List<CameraShot> shots, int endMs, Tracking tracking) {
    }

    /**
     * @param shot where the ball went, which for a ball appealed for is nowhere
     * @return the review of the ball, or empty if it had none
     */
    static Optional<Reviewing> of(MomentBall ball, Shot shot, Trajectory trajectory, BowlingAction action) {
        Appeal appeal = ball.result().appeal();
        if (appeal == null
                || appeal.status() != Appeal.Status.UPHELD && appeal.status() != Appeal.Status.OVERTURNED) {
            return Optional.empty();
        }
        BattingHand hand = ball.result().batter().battingAttributes().hand();
        BallTracking tracked = appeal.type() == WicketType.LBW && shot.nowhere()
                ? BallTracking.of(trajectory, ball.bowler().bowlingAttributes().speedInMph(), action, hand, appeal)
                .orElse(null)
                : null;
        return Optional.of(new Reviewing(appeal, tracked));
    }

    /**
     * @return the scene the ball-tracking needs, in which the ball strikes the pad where the tracking has it, or empty
     * if there's no tracking and the ball is shown as any other is
     */
    Optional<Scene> scene(int offSign) {
        return Optional.ofNullable(tracked).map(found -> new Scene.Pad(found.impact(), found.impact().x() * offSign));
    }

    /**
     * @param live the cues of the ball as it would be shown had nobody reviewed it
     */
    Staged stage(Flight.Timeline timeline, List<Cue> live) {
        int event = timeline.eventMs();
        int liveEnd = event + LIVE_FOR_MS;
        int verdictMs = liveEnd + VERDICT_AFTER_MS;
        int end = verdictMs + CELEBRATE_AFTER_MS + TAIL_MS;
        // The appeal, the decision and the celebrating are told here, with the review between them
        List<Cue> cues = new ArrayList<>(live.stream().filter(cue -> cue.kind() != CueKind.APPEAL
                && cue.kind() != CueKind.FINGER && cue.kind() != CueKind.CELEBRATE).toList());
        cues.add(new Cue(event + APPEAL_AFTER_MS, CueKind.APPEAL, null, null));
        int answerMs = event + DECISION_AFTER_MS;
        cues.add(appeal.givenOut() ? new Cue(answerMs, CueKind.FINGER, Cast.UMPIRE, null)
                : new Cue(answerMs, CueKind.SIGNAL, Cast.UMPIRE, Signal.NOT_OUT.name()));
        // The batter asks for their own; the fielding captain isn't known, so the bowler asks for theirs
        cues.add(new Cue(event + REVIEW_AFTER_MS, CueKind.REVIEW,
                appeal.reviewer() == Appeal.Side.BATTING ? Cast.STRIKER : Cast.BOWLER, null));
        Verdict verdict = appeal.out() ? Verdict.OUT : Verdict.NOT_OUT;
        cues.add(new Cue(verdictMs, CueKind.VERDICT, Cast.UMPIRE, verdict.name()));
        cues.add(new Cue(verdictMs + CELEBRATE_AFTER_MS, CueKind.CELEBRATE, null, null));

        if (tracked == null) {
            return new Staged(cues, Cameras.review(timeline, answerMs, liveEnd, verdictMs, end), end, null);
        }
        int from = Math.max(timeline.releaseMs(),
                (timeline.pitched() ? timeline.pitchMs() : timeline.batMs()) - TRACKING_FROM_MS);
        int until = tracked.projectedUntilMs(timeline.batMs()) + TRACKING_HELD_MS;
        return new Staged(cues, Cameras.tracked(timeline, answerMs, liveEnd, verdictMs, end, from, until), end,
                tracked.tracking(timeline, appeal));
    }
}
