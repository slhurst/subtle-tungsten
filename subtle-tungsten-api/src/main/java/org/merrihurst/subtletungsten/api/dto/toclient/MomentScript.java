package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.model.pitch.End;

import java.util.List;

/**
 * A few seconds of one ball for the page to play in 3D: where everything is and when, worked out on the server so that
 * the page only draws it. {@code docs/3d-moments.md} fixes its shape ("The contract"), which the page's script relies
 * on, so a change here is a change there.
 * <p>
 * Places are in metres from the middle of the pitch. The ball is always bowled towards {@code +z}, whichever end it was
 * really bowled from, so the striker's stumps are at {@code z = +10.06}; {@code y} is up; and {@code +x} is a
 * right-hander's off side. The rope is a circle about the middle of the pitch. Times are in milliseconds from the start
 * of the script.
 *
 * @param seed       what the page takes its variety from, made from the match, innings, over and ball numbers, so a
 *                   moment looks the same every time it's played
 * @param durationMs how long the script runs, which is longer than it's watched for when the cameras skip the start
 * @param end        the end the ball was bowled towards, for a ground that isn't the same all the way round
 * @param tracks     where each actor is, in the order the contract lists them
 * @param cues       what happens when, in time order
 * @param shots      the cameras, in the order they're shown
 */
public record MomentScript(int seed, int durationMs, End end, MomentGround ground, MomentCast cast, List<Track> tracks,
                           List<Cue> cues, List<CameraShot> shots) {

    public MomentScript {
        tracks = List.copyOf(tracks);
        cues = List.copyOf(cues);
        shots = List.copyOf(shots);
    }

    /**
     * @param boundaryM how far the rope is from the middle of the pitch, in metres
     */
    public record MomentGround(int boundaryM) {
    }

    /**
     * @param bowlerPace how quick the bowler is, which sets the run-up
     */
    public record MomentCast(boolean strikerLeftHanded, boolean bowlerLeftArm, Pace bowlerPace) {
    }

    public enum Pace {
        FAST, MEDIUM, SPIN
    }

    /**
     * @param actor     {@code ball}, {@code bowler}, {@code striker}, {@code nonStriker}, {@code keeper},
     *                  {@code umpire}, {@code squareLegUmpire}, or a fielder by the name of its field position, e.g.
     *                  {@code SECOND_SLIP}
     * @param keyframes where the actor is, in time order. The page moves it in straight lines between them; before the
     *                  first it's at the first (the ball is hidden), and after the last it stays there
     */
    public record Track(String actor, List<Keyframe> keyframes) {

        public Track {
            keyframes = List.copyOf(keyframes);
        }
    }

    /**
     * @param t milliseconds from the start of the script
     */
    public record Keyframe(int t, double x, double y, double z) {

        /**
         * @return the keyframe with its place rounded to the millimetre, which is all the page can show and keeps the
         * script small
         */
        public static Keyframe at(int t, double x, double y, double z) {
            return new Keyframe(t, millimetres(x), millimetres(y), millimetres(z));
        }

        private static double millimetres(double metres) {
            // Adding zero turns a negative zero into a plain one, which would otherwise be written as "-0.0"
            return Math.round(metres * 1_000) / 1_000.0 + 0.0;
        }
    }

    /**
     * Something the page hangs a pose, a sound or the stumps' flight off.
     *
     * @param t      milliseconds from the start of the script
     * @param actor  who it's about, for the kinds that have someone: the catcher of a {@link CueKind#CATCH} or
     *               {@link CueKind#DROP}, the umpire of a {@link CueKind#FINGER}; otherwise {@code null}
     * @param detail the {@link Stroke}'s name for a {@link CueKind#BAT}; otherwise {@code null}
     */
    public record Cue(int t, CueKind kind, String actor, String detail) {
    }

    public enum CueKind {
        RELEASE, PITCH, BAT, STUMPS, CATCH,
        /** A catch put down, which nothing sends yet. */
        DROP,
        ROPE, APPEAL, FINGER, CELEBRATE
    }

    /** What the batter did with the bat, for a {@link CueKind#BAT}. */
    public enum Stroke {
        FORWARD, BACK, DRIVE, CUT, PULL, SWEEP, LOFT, LEAVE, MISS
    }

    /**
     * One camera's turn. It plays the script from {@code fromMs} to {@code toMs}, so a later shot that goes back over
     * what an earlier one showed is a replay.
     *
     * @param rate   how fast it plays, as a multiple of real speed, so under 1 is slow motion
     * @param replay whether to put the replay tag up
     */
    public record CameraShot(CameraKind kind, int fromMs, int toMs, double rate, boolean replay) {
    }

    public enum CameraKind {
        BEHIND_ARM, SIDE_ON, STUMP, FOLLOW_BALL, WIDE
    }
}
