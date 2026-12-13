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
 * @param tracking   the ball-tracking of a reviewed appeal for LBW, or {@code null} for any other ball
 */
public record MomentScript(int seed, int durationMs, End end, MomentGround ground, MomentCast cast, List<Track> tracks,
                           List<Cue> cues, List<CameraShot> shots, Tracking tracking) {

    public MomentScript {
        tracks = List.copyOf(tracks);
        cues = List.copyOf(cues);
        shots = List.copyOf(shots);
    }

    /**
     * A script of a ball that wasn't reviewed, so has no ball-tracking.
     */
    public MomentScript(int seed, int durationMs, End end, MomentGround ground, MomentCast cast, List<Track> tracks,
                        List<Cue> cues, List<CameraShot> shots) {
        this(seed, durationMs, end, ground, cast, tracks, cues, shots, null);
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
     *               {@link CueKind#DROP}, the umpire of a {@link CueKind#FINGER} or a {@link CueKind#VERDICT}, whoever
     *               asks for a {@link CueKind#REVIEW}, the thrower of a {@link CueKind#THROW}, whoever broke the
     *               wicket of a {@link CueKind#STUMPS} that the ball didn't hit by itself, and {@code striker} or
     *               {@code bowler} for a {@link CueKind#CELEBRATE} that is the batting or the fielding side's
     *               occasion; otherwise {@code null}
     * @param detail the {@link Stroke}'s name for a {@link CueKind#BAT}, the {@link Verdict}'s for a
     *               {@link CueKind#VERDICT}, and {@code MILESTONE} or {@code WIN} for a {@link CueKind#CELEBRATE}
     *               of one; otherwise {@code null}
     */
    public record Cue(int t, CueKind kind, String actor, String detail) {
    }

    public enum CueKind {
        RELEASE, PITCH, BAT, STUMPS, CATCH,
        /** A catch or a stumping put down. */
        DROP,
        /** A fielder who has gathered the ball lets it go at the stumps. */
        THROW,
        ROPE, APPEAL, FINGER, CELEBRATE,
        /** A side asks for the umpire's decision to be reviewed, with the T-sign. */
        REVIEW,
        /** The umpire gives the decision the review came to, which may be the one already given. */
        VERDICT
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
        BEHIND_ARM, SIDE_ON, STUMP, FOLLOW_BALL, WIDE,
        /** Close on whoever the {@link CueKind#CELEBRATE} is about. */
        CELEBRATION,
        /**
         * The ball-tracking picture of a script that has a {@link Tracking}: the ball's path alone, then where it was
         * going. Its span runs from the release to after the last of the projected path.
         */
        TRACKING
    }

    /**
     * What ball-tracking shows of a reviewed appeal for LBW. The ball's real path is its track up to
     * {@code impactAt}; this adds where it would have gone had the pad not been there, and the three things the law
     * asks of it, which always lead to the verdict.
     *
     * @param pitchedAt   where and when the ball pitched, or {@code null} for a full toss
     * @param impactAt    where and when it struck the pad
     * @param projected   where it would have gone from there, the first keyframe being {@code impactAt}, with one
     *                    exactly in the plane of the stumps. One that misses the stumps carries on a little past
     *                    them. Its times are slowed so that it can be watched, and aren't how fast the ball was going
     * @param pitching    {@link Judgement#IN_LINE}, {@link Judgement#OUTSIDE_OFF} or {@link Judgement#OUTSIDE_LEG};
     *                    {@code null} for a full toss
     * @param impact      {@link Judgement#IN_LINE}, {@link Judgement#OUTSIDE_OFF}, {@link Judgement#OUTSIDE_LEG} or
     *                    {@link Judgement#UMPIRES_CALL}
     * @param wickets     {@link Judgement#HITTING}, {@link Judgement#MISSING} or {@link Judgement#UMPIRES_CALL}
     * @param decision    what the umpire gave on the field
     * @param verdict     what the review came to
     * @param umpiresCall whether the verdict is only the umpire's decision left standing, because a judgement was
     *                    {@link Judgement#UMPIRES_CALL} and none of them saved the batter outright
     */
    public record Tracking(Keyframe pitchedAt, Keyframe impactAt, List<Keyframe> projected, Judgement pitching,
                           Judgement impact, Judgement wickets, Verdict decision, Verdict verdict,
                           boolean umpiresCall) {

        public Tracking {
            projected = List.copyOf(projected);
        }
    }

    /** What ball-tracking makes of one of the three things an LBW depends on. */
    public enum Judgement {
        IN_LINE, OUTSIDE_OFF, OUTSIDE_LEG, HITTING, MISSING,
        /** Too close for the technology to overrule the umpire, whose decision stands as far as this goes. */
        UMPIRES_CALL
    }

    public enum Verdict {
        OUT, NOT_OUT
    }
}
