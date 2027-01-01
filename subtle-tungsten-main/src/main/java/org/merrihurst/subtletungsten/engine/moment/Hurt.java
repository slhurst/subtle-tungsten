package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Blow;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.field.Shot;

import java.util.Optional;

/**
 * A ball that hurt the batter, who retires: where it hit them, and what the moment goes on to show once the ball is
 * done with. The engine says only that the ball hurt them and how badly, so where it hit is made up to fit: a
 * concussion is a blow on the helmet; any other hurt is one in the ribs off a ball they didn't hit, and a rap on the
 * gloves off one they did, which is how a ball that hurts the batter still goes where the scorecard says it went.
 *
 * @param blow   where the ball hit the striker
 * @param downMs when they give in to it, which is once any runs have been run
 * @param endMs  when the script ends, which leaves time for those near them to come over
 * @param off    which way the striker's off side is, as a sign of x, which is the side they are then filmed from
 */
record Hurt(Blow blow, int downMs, int endMs, int off) {

    /** How long the picture stays with a batter who has gone down. */
    static final int HOLD_MS = 2_800;

    /** How long after the blow a batter who isn't running gives in to it, and after the last run one who is. */
    private static final int GIVES_IN_MS = 450;
    private static final int GIVES_IN_AFTER_RUNNING_MS = 250;

    /**
     * @param result the ball as the scorecard has it, which says whether it hurt the batter and how badly
     * @param shot   where the ball went, as the script shows it
     * @return where the ball hit the batter, or empty if it didn't hurt them. A ball that was a chance put down is
     * shown as that and nothing else. A wicket or an appeal needs no such care, since
     * {@link BallResult#withRetired} gives nobody a ball they were out to or appealed against for
     */
    static Optional<Blow> blow(BallResult result, Shot shot) {
        RetiredHurt retired = result.retired();
        if (retired == null || result.missed() != null) {
            return Optional.empty();
        }
        if (retired.injury() == RetiredHurt.Injury.CONCUSSION) {
            return Optional.of(Blow.HEAD);
        }
        return Optional.of(shot.nowhere() ? Blow.BODY : Blow.HAND);
    }

    /**
     * @param flight the ball's flight, which says when it hits them and when any runs are done with
     * @return the blow, timed to follow what the ball itself shows
     */
    static Hurt of(Blow blow, Flight flight, int off) {
        Flight.Timeline timeline = flight.timeline();
        Flight.Running running = flight.running();
        int downMs = running == null ? timeline.batMs() + GIVES_IN_MS
                : running.doneMs() + GIVES_IN_AFTER_RUNNING_MS;
        return new Hurt(blow, downMs, Math.max(timeline.endMs(), downMs + HOLD_MS), off);
    }
}
