package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Stroke;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Length;

/**
 * Which stroke the batter played. The engine decides where a ball went, not how it was hit, so the stroke is the one
 * that would send a ball of that length there, unless the batter played one of the unorthodox ones, which it records. One
 * of those that missed the ball is drawn as any other miss is.
 */
final class Strokes {

    private Strokes() {
    }

    /**
     * @param shot where the ball went, which isn't nowhere
     * @param spin whether a spinner bowled it, as only they are swept
     * @return the stroke that got bat on a ball of that length and sent it there
     */
    static Stroke of(Scene scene, Shot shot, Length length, boolean spin) {
        boolean shortBall = length == Length.SHORT || length == Length.BACK_OF_LENGTH;
        return switch (scene) {
            case Scene.Bowled _, Scene.Stumped _ -> Stroke.MISS;
            case Scene.Struck _ -> Stroke.FLINCH;
            case Scene.Lbw _, Scene.Pad _ -> Stroke.PADDED;
            // Right back, to tread on the stumps
            case Scene.HitWicket _ -> Stroke.BACK;
            case Scene.Caught caught when caught.edge() -> shortBall ? Stroke.BACK : Stroke.FORWARD;
            case Scene.Dropped dropped when dropped.edge() -> shortBall ? Stroke.BACK : Stroke.FORWARD;
            case Scene.Caught _, Scene.Dropped _, Scene.Boundary _, Scene.Played _, Scene.RunOut _ ->
                    switch (shot.kind()) {
                        case ORTHODOX -> hit(shot, shortBall, spin);
                        case RAMP -> Stroke.RAMP;
                        case REVERSE_SWEEP -> Stroke.REVERSE_SWEEP;
                        case SWITCH_HIT -> Stroke.SWITCH_HIT;
                    };
        };
    }

    private static Stroke hit(Shot shot, boolean shortBall, boolean spin) {
        int angle = shot.angle();
        boolean lofted = shot.aerial() && shot.reach() > 60;
        if (shortBall) {
            if (angle <= -30 && angle >= -140) {
                return Stroke.PULL;
            }
            if (lofted) {
                return Stroke.LOFT;
            }
            return angle >= 50 && angle <= 140 ? Stroke.CUT : Stroke.BACK;
        }
        if (lofted) {
            return Stroke.LOFT;
        }
        if (spin && angle <= -60 && angle >= -150) {
            return Stroke.SWEEP;
        }
        return Math.abs(angle) <= 70 && shot.reach() >= 40 ? Stroke.DRIVE : Stroke.FORWARD;
    }

    /**
     * @return whether the batter comes forward to play it, rather than staying back or not playing at all
     */
    static boolean forward(Stroke stroke) {
        return switch (stroke) {
            case FORWARD, DRIVE, SWEEP, LOFT, RAMP, REVERSE_SWEEP, SWITCH_HIT -> true;
            case BACK, CUT, PULL, LEAVE, MISS, PADDED, FLINCH -> false;
        };
    }
}
