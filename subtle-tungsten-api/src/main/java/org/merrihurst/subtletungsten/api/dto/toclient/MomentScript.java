package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.End;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A few seconds of one ball for the page to play in 3D: where everything is and when, worked out on the server so that
 * the page only draws it. {@code docs/3d-moments.md} fixes its shape ("The contract"), which the page's script relies
 * on, so a change here is a change there.
 * <p>
 * Places are in metres from the middle of the pitch. The ball is always bowled towards {@code +z}, whichever end it was
 * really bowled from, so the striker's stumps are at {@code z = +10.06}; {@code y} is up; and {@code +x} is a
 * right-hander's off side. The rope is about the middle of the pitch, and a circle unless its ground says otherwise. Times are in milliseconds from the start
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
     * Where a moment is played. Only {@code boundaryM} is always there: a script the server sends says nothing else,
     * because the rest is the same for every moment of a match and is sent once, as {@link MomentSetting}. What's
     * {@code null} here the page takes from that, or draws as a plain ground.
     *
     * @param boundaryM   how far the rope is from the middle of the pitch, in metres
     * @param stands      the stands, in order round the ground, none overlapping; empty for a ground with none
     * @param floodlights whether the ground has floodlights, and whether they're on
     * @param crowd       whose colours the crowd is in
     * @param sky         what the weather is doing
     * @param light       the time of day
     * @param boards      the sponsors on the boards round the rope, which take turns along it; empty for a ground
     *                    with none
     * @param boundary    the rope's distance on each of 16 bearings, as {@code Boundary} has them, from bearing 0
     *                    as {@link MomentStand}'s are, for a rope that isn't round; {@code null} for a round one,
     *                    {@code boundaryM} away all round, which a page too old to know of shapes draws every rope as
     */
    public record MomentGround(int boundaryM, List<MomentStand> stands, Floodlights floodlights, Crowd crowd,
                               Sky sky, Light light, List<Brand> boards, List<Double> boundary) {

        public MomentGround {
            stands = stands == null ? null : List.copyOf(stands);
            boards = boards == null ? null : List.copyOf(boards);
            boundary = boundary == null ? null : List.copyOf(boundary);
        }

        /**
         * A ground whose rope is round, or isn't said to be anything else.
         */
        public MomentGround(int boundaryM, List<MomentStand> stands, Floodlights floodlights, Crowd crowd,
                            Sky sky, Light light, List<Brand> boards) {
            this(boundaryM, stands, floodlights, crowd, sky, light, boards, null);
        }

        /**
         * @return the radii a ground with this rope sends, which are none for a round one
         */
        public static List<Double> shapeOf(Boundary rope) {
            return rope.circular() ? null : rope.radiiM();
        }

        /**
         * @return the same ground, with its rope that shape
         */
        public MomentGround shaped(List<Double> radii) {
            return new MomentGround(boundaryM, stands, floodlights, crowd, sky, light, boards, radii);
        }

        /**
         * A ground with no sponsors' boards said about it.
         */
        public MomentGround(int boundaryM, List<MomentStand> stands, Floodlights floodlights, Crowd crowd, Sky sky,
                            Light light) {
            this(boundaryM, stands, floodlights, crowd, sky, light, null);
        }

        /**
         * A ground that only says where its rope is.
         */
        public MomentGround(int boundaryM) {
            this(boundaryM, null, null, null, null, null, null, null);
        }

        /**
         * @return the same ground under another sky and in another light
         */
        public MomentGround under(Sky newSky, Light newLight) {
            return new MomentGround(boundaryM, stands, floodlights, crowd, newSky, newLight, boards, boundary);
        }
    }

    /**
     * One stand, as a band of seats behind the rope. A bearing is in degrees round the ground from the middle of the
     * pitch: 0 is straight beyond end {@link End#A}, and it grows towards a right-hander's off side when the ball is
     * bowled towards that end.
     *
     * @param fromDeg where it starts
     * @param toDeg   where it ends, which is more than {@code fromDeg} and may be more than 360
     * @param rows    how many rows of seats it has, which with its length is its capacity, and sets how deep and how
     *                high it is
     * @param fill    how much of it is filled, from 0 to 1; 0 unless it's {@link StandState#OPEN}
     */
    public record MomentStand(String name, double fromDeg, double toDeg, int rows, StandState state, double fill) {
    }

    public enum StandState {
        OPEN,
        /** Closed while it's extended: its seats are there, with nobody in them. */
        CLOSED,
        /** A new stand going up, which nobody has sat in yet. */
        BUILDING
    }

    public enum Floodlights {
        NONE, OFF, ON
    }

    /**
     * @param home      the home club's colour, as a CSS hex colour
     * @param away      the visitors'
     * @param homeShare how much of the crowd is the home club's, from 0 to 1
     */
    public record Crowd(String home, String away, double homeShare) {
    }

    public enum Sky {
        CLEAR, CLOUDY, OVERCAST,
        /** Overcast, with rain that has stopped play today or will. */
        RAIN
    }

    public enum Light {
        DAY,
        /** The first innings of a limited-overs match in the evening, or a day-night one's twilight. */
        EVENING,
        /** In the dark under the lights: the evening's second innings, or the end of a day-night match's day. */
        NIGHT
    }

    /**
     * @param bowlerPace  how quick the bowler is, which sets the run-up
     * @param batting     what the batters wear, or {@code null} to take it from the match's {@link MomentSetting}
     * @param fielding    what the fielding side wears, likewise
     * @param category    whose game it is, which the players' figures show. The umpires are the same in either
     * @param ballRadiusM how big the ball is, which is a little smaller in the women's game
     * @param bowlerAction how the bowler looks as they bowl, or {@code null} for the plain action of their pace
     * @param looks        what each actor looks like, by their name in the script; {@code null}, or without one of
     *                     them, for the page's plain figure
     */
    public record MomentCast(boolean strikerLeftHanded, boolean bowlerLeftArm, Pace bowlerPace, Kit batting,
                             Kit fielding, Category category, double ballRadiusM, BowlerAction bowlerAction,
                             Map<String, Look> looks) {

        /** A men's ball, 22.4 to 22.9 cm round. */
        public static final double MENS_BALL_RADIUS_M = 0.036;
        /** A women's ball, 21.0 to 22.5 cm round. */
        public static final double WOMENS_BALL_RADIUS_M = 0.035;

        public MomentCast {
            Objects.requireNonNull(category, "category");
            // Kept in the order given, which is the contract's
            looks = looks == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(looks));
        }

        public MomentCast(boolean strikerLeftHanded, boolean bowlerLeftArm, Pace bowlerPace, Kit batting,
                          Kit fielding, Category category, double ballRadiusM) {
            this(strikerLeftHanded, bowlerLeftArm, bowlerPace, batting, fielding, category, ballRadiusM, null, null);
        }

        /**
         * A men's cast.
         */
        public MomentCast(boolean strikerLeftHanded, boolean bowlerLeftArm, Pace bowlerPace, Kit batting,
                          Kit fielding) {
            this(strikerLeftHanded, bowlerLeftArm, bowlerPace, batting, fielding, Category.MEN, MENS_BALL_RADIUS_M);
        }

        /**
         * A men's cast that doesn't say what it wears.
         */
        public MomentCast(boolean strikerLeftHanded, boolean bowlerLeftArm, Pace bowlerPace) {
            this(strikerLeftHanded, bowlerLeftArm, bowlerPace, null, null);
        }

        /**
         * @return the cast in the category's game, with its ball
         */
        public MomentCast withCategory(Category category) {
            return new MomentCast(strikerLeftHanded, bowlerLeftArm, bowlerPace, batting, fielding, category,
                    category == Category.WOMEN ? WOMENS_BALL_RADIUS_M : MENS_BALL_RADIUS_M, bowlerAction, looks);
        }

        /**
         * @return the cast with the bowler bowling so
         */
        public MomentCast withBowlerAction(BowlerAction bowlerAction) {
            return new MomentCast(strikerLeftHanded, bowlerLeftArm, bowlerPace, batting, fielding, category,
                    ballRadiusM, bowlerAction, looks);
        }

        /**
         * @return the cast with its actors looking so
         */
        public MomentCast withLooks(Map<String, Look> looks) {
            return new MomentCast(strikerLeftHanded, bowlerLeftArm, bowlerPace, batting, fielding, category,
                    ballRadiusM, bowlerAction, looks);
        }
    }

    /**
     * What somebody looks like, whatever they wear.
     *
     * @param skin   a CSS hex colour
     * @param hair   a CSS hex colour
     * @param height how tall they are against the usual height of a man, or of a woman in a women's match, which is 1
     */
    public record Look(String skin, String hair, double height) {
    }

    /**
     * How a bowler looks as they bowl, which is their own: no two bowlers' actions are quite alike. Where the ball is
     * let go follows from it, and is in the ball's track.
     *
     * @param style    the kind of bowler, which the pace alone doesn't say: a wrist spinner's action isn't a finger
     *                 spinner's
     * @param armDeg   how far the bowling arm is from upright as the ball goes, from 0 for a high arm to round-arm
     * @param openness how far the bowler's chest is turned to the batter at the gather, from 0 for side-on to 1 for
     *                 chest-on
     * @param leap     how high the bowler bounds into the crease, in metres
     * @param frontArm how high the leading arm reaches at the gather, in metres from the ground
     * @param flourish how much the bowler makes of the follow-through, from 0 to 1
     * @param stoop    how far the bowler bends forward running in and at the crease, from 0 for upright to 1
     */
    public record BowlerAction(BowlerStyle style, double armDeg, double openness, double leap, double frontArm,
                               double flourish, double stoop) {
    }

    /** The kinds of bowler, as the stage draws their actions. */
    public enum BowlerStyle {
        FAST, FAST_MEDIUM, MEDIUM, FINGER_SPIN, WRIST_SPIN
    }

    /**
     * What a side wears, each a CSS hex colour: whites with the club's cap in a multi-day match, and the club's
     * colours otherwise.
     *
     * @param cap     the cap's colour, and a batter's helmet's
     * @param sponsor whose name is on the shirt's front, or {@code null} for none
     */
    public record Kit(String shirt, String trousers, String cap, Brand sponsor) {

        /**
         * A kit with no sponsor on it.
         */
        public Kit(String shirt, String trousers, String cap) {
            this(shirt, trousers, cap, null);
        }
    }

    /**
     * A sponsor as the stage shows it, on a shirt or a board.
     *
     * @param name   what's written
     * @param colour the ground it's written on, a CSS hex colour
     * @param trim   what it's written in
     */
    public record Brand(String name, String colour, String trim) {
    }

    /**
     * What every moment of a match shares, sent once with each reply and not in every script: where it's played and
     * what the sides wear.
     *
     * @param ground   the ground in full
     * @param batting  what the batting side wears, or {@code null} for the page's own colours
     * @param fielding what the fielding side wears, likewise
     * @param ball     the colour of the ball, a CSS hex colour, or {@code null} for the page's own
     */
    public record MomentSetting(MomentGround ground, Kit batting, Kit fielding, String ball) {
    }

    public enum Pace {
        FAST, MEDIUM, SPIN
    }

    /**
     * @param actor     {@code ball}, {@code bowler}, {@code striker}, {@code nonStriker}, {@code keeper},
     *                  {@code umpire}, {@code squareLegUmpire}, or a fielder by the name of its field position, e.g.
     *                  {@code SECOND_SLIP}. A season's moment has none of those: its actors are the club's side,
     *                  {@code squad1} to {@code squad11}, the first of them the captain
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
     *               {@link CueKind#DROP}, the umpire of a {@link CueKind#FINGER}, a {@link CueKind#VERDICT}, a
     *               {@link CueKind#NO_BALL} or a {@link CueKind#SIGNAL}, whoever asks for a
     *               {@link CueKind#REVIEW}, the batter of a {@link CueKind#WALK_OFF}, the striker of a
     *               {@link CueKind#BLOW} and of the {@link CueKind#HURT} that follows it, the fielder of a
     *               {@link CueKind#GATHER}, the thrower of a {@link CueKind#THROW} and whoever takes it of a
     *               {@link CueKind#TAKE}, whoever broke the wicket of a {@link CueKind#STUMPS} that the ball
     *               didn't hit by itself, {@code striker} or {@code bowler} for a {@link CueKind#CELEBRATE} that
     *               is the batting or the fielding side's occasion, and the captain for a season's
     *               {@link CueKind#CELEBRATE} and for a {@link CueKind#TROPHY}; otherwise {@code null}
     * @param detail the {@link Stroke}'s name for a {@link CueKind#BAT}, the {@link Verdict}'s for a
     *               {@link CueKind#VERDICT}, the {@link Signal}'s for a {@link CueKind#SIGNAL}, the
     *               {@link Blow}'s for a {@link CueKind#BLOW}, {@code MILESTONE} or {@code WIN} for a
     *               {@link CueKind#CELEBRATE} of one and {@code SEASON} for a season's, and {@code LEAGUE} or
     *               {@code CUP} for a {@link CueKind#TROPHY}; otherwise {@code null}
     */
    public record Cue(int t, CueKind kind, String actor, String detail) {
    }

    public enum CueKind {
        RELEASE, PITCH, BAT, STUMPS, CATCH,
        /** A catch or a stumping put down. */
        DROP,
        /**
         * A fielder picks the ball up where its track has it, and has it in their hand from then on, whatever its
         * track says, until the {@link #THROW} that may follow.
         */
        GATHER,
        /** A fielder who has gathered the ball lets it go at the stumps. */
        THROW,
        /**
         * Whoever is at the stumps takes a throw that breaks no wicket, where the ball's track ends, and has the ball
         * from then on, wherever they go.
         */
        TAKE,
        ROPE, APPEAL, FINGER, CELEBRATE,
        /** The umpire calls a no-ball, with an arm out, as soon as the ball is let go. */
        NO_BALL,
        /** An umpire signals something other than out, which is the {@link Signal} in the detail. */
        SIGNAL,
        /** A batter who is out sets off for the pavilion, which the last leg of their track is. */
        WALK_OFF,
        /** A side asks for the umpire's decision to be reviewed, with the T-sign. */
        REVIEW,
        /** The umpire gives the decision the review came to, which may be the one already given. */
        VERDICT,
        /** In a season's moment, the captain lifts the trophy they have been holding. */
        TROPHY,
        /**
         * The ball hits the striker, where the ball's track has it at that time: on the helmet, in the ribs or on the
         * gloves, which is the {@link Blow} in the detail. It comes with the {@link #BAT} of the same time.
         */
        BLOW,
        /** The striker gives in to a {@link #BLOW}, where they have got to, and those near them come over. */
        HURT
    }

    /** Where a ball that hurts the striker hits them, for a {@link CueKind#BLOW}. */
    public enum Blow {
        /** On the helmet, as they duck into it. */
        HEAD,
        /** In the ribs, on the side the bowler is. */
        BODY,
        /** On the gloves, as they play the stroke the {@link CueKind#BAT} names, so the ball goes where it was hit. */
        HAND
    }

    /** What an umpire says with a {@link CueKind#SIGNAL}. */
    public enum Signal {
        FOUR, SIX,
        /** An appeal turned down, with a shake of the head. */
        NOT_OUT
    }

    /** What the batter did with the bat, for a {@link CueKind#BAT}. */
    public enum Stroke {
        FORWARD, BACK, DRIVE, CUT, PULL, SWEEP, LOFT, LEAVE, MISS,
        /** Beaten by a ball that hits the pad, with the bat still coming down behind it. */
        PADDED,
        /** Helped up over the keeper's shoulder, to either side: a scoop to leg is a ramp too. */
        RAMP,
        /** Swept to the off side with the bat turned over, the batter's hands having changed places on it. */
        REVERSE_SWEEP,
        /** Swept to the off side by a batter who has turned round to bat with the other hand. */
        SWITCH_HIT,
        /** Flinching from a ball that hits them, with the bat nowhere near it: the {@link CueKind#BLOW} says where. */
        FLINCH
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
        /** Close on where the ball is caught or put down in the field, from the striker's side of it. */
        CATCH,
        /**
         * Close on the umpire of the {@link CueKind#FINGER} or the {@link CueKind#SIGNAL}, or of the {@link CueKind#VERDICT} once that is nearer, from
         * the wicket's side of them.
         */
        UMPIRE,
        /** Close on whoever the {@link CueKind#CELEBRATE} is about. */
        CELEBRATION,
        /**
         * Close on the striker where they are as the shot ends, with room for those who come over to them. It is
         * filmed from the off side of the stance they took guard in and from nearer the middle of the pitch than they
         * are, and the script keeps everybody else out from between.
         */
        STRIKER,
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
