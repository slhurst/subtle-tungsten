package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CameraShot;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Look;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentCast;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentStand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Pace;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Track;
import org.merrihurst.subtletungsten.model.pitch.End;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Scripts a season's moment ({@code docs/3d-moments.md}, "Season moments"): a title, a cup or a promotion, celebrated
 * by the club's side on the outfield in front of the ground's biggest stand. Unlike a ball's, the script follows from
 * nothing the engine modelled, so it is a short fixed one, varied a little by its seed.
 * <p>
 * A trophy's is the side running in to gather round the captain, who lifts it. A promotion's has no trophy: the side
 * jogs a lap of honour along the rope and stops to salute the crowd. Neither has a ball, a batter or an umpire, so the
 * page draws only the side.
 */
public final class SeasonDirector {

    /** How many are in the side. The first is the captain. */
    public static final int SQUAD = 11;

    /** The cue's detail that says a celebration is a season's. */
    public static final String SEASON = "SEASON";

    /** How far inside the rope the side gathers round the trophy, in metres, which leaves room behind for the crowd. */
    static final double GATHER_INSIDE_ROPE_M = 14;

    /** How far inside the rope a lap of honour is run. */
    static final double LAP_INSIDE_ROPE_M = 5;

    /**
     * How near the line of the pitch the celebration may be, in degrees round the ground, so that the sight screen
     * isn't what's behind it.
     */
    static final double CLEAR_OF_SCREEN_DEG = 12;

    /** How near a sight screen a lap of honour ends, in degrees, for it to be run towards the screen and not past it. */
    private static final double SCREEN_NEAR_DEG = 40;

    /** When the trophy goes up, which is when the celebrating starts. */
    static final int LIFT_MS = 2_500;

    /** When the side has stopped its lap of honour, which is when its celebrating starts. */
    static final int LAP_ENDS_MS = 3_400;

    /** How long the celebrating is watched for. */
    private static final int HOLD_MS = 4_200;

    /** How long before the celebration starts the camera is already close, so the lift isn't cut to as it happens. */
    private static final int CLOSE_BEFORE_MS = 500;

    /** How fast the side jogs its lap, in metres a second. */
    private static final double LAP_SPEED = 3.3;

    private static final long SALT = 0x5EA50AL;

    private SeasonDirector() {
    }

    /**
     * @return the name the script gives a member of the side, counting from 1, the captain
     */
    public static String actor(int number) {
        return "squad" + number;
    }

    public static MomentScript script(SeasonScene scene) {
        MomentGround ground = scene.ground();
        int rope = Math.max(MomentBall.MIN_BOUNDARY_M, ground.boundaryM());
        SplittableRandom random = new SplittableRandom(scene.seed() ^ SALT);
        double bearing = Math.toRadians(bearing(ground.stands(), random.nextBoolean()));
        boolean trophy = scene.kind().trophy();
        List<Track> tracks = trophy ? gathering(rope, bearing, random) : lap(rope, bearing, random);
        int partyMs = trophy ? LIFT_MS : LAP_ENDS_MS;
        int endMs = partyMs + HOLD_MS;
        List<Cue> cues = new ArrayList<>();
        if (trophy) {
            cues.add(new Cue(LIFT_MS, CueKind.TROPHY, actor(1), scene.kind().name()));
        }
        cues.add(new Cue(partyMs, CueKind.CELEBRATE, actor(1), SEASON));
        List<CameraShot> shots = List.of(
                new CameraShot(CameraKind.WIDE, 0, partyMs - CLOSE_BEFORE_MS, 1, false),
                new CameraShot(CameraKind.CELEBRATION, partyMs - CLOSE_BEFORE_MS, endMs, 1, false));
        MomentGround played = new MomentGround(rope, ground.stands(), ground.floodlights(), ground.crowd(),
                ground.sky(), ground.light(), ground.boards(), ground.boundary());
        // The ground is drawn as it's listed, with bearing 0 towards +z, which is a ball bowled towards end A
        Map<String, Look> looks = new LinkedHashMap<>();
        for (int number = 1; number <= SQUAD; number++) {
            looks.put(actor(number), Looks.of(scene.player(number)));
        }
        // Nobody bats or bowls, so the cast's hands and pace are only there because a script has them
        return new MomentScript(scene.seed(), endMs, End.A, played,
                new MomentCast(false, false, Pace.MEDIUM, scene.kit(), scene.kit()).withLooks(looks),
                tracks, cues, shots);
    }

    /**
     * @return the bearing the side celebrates on, in degrees: before the middle of the biggest stand that's open, or
     * square of the pitch at a ground with none, and never in front of a sight screen
     */
    static double bearing(List<MomentStand> stands, boolean clockwise) {
        double middle = (stands == null ? List.<MomentStand>of() : stands).stream()
                .filter(stand -> stand.state() == StandState.OPEN)
                .max(Comparator.comparingDouble(stand -> stand.rows() * (stand.toDeg() - stand.fromDeg())))
                .map(stand -> (stand.fromDeg() + stand.toDeg()) / 2).orElse(90.0);
        double round = ((middle % 360) + 360) % 360;
        double fromScreen = fromScreen(round);
        if (Math.abs(fromScreen) >= CLEAR_OF_SCREEN_DEG) {
            return round;
        }
        // A stand right behind the bowler's arm is celebrated in front of to one side, whichever the seed says when
        // it's dead centre
        double side = fromScreen > 0 || (fromScreen == 0 && clockwise) ? 1 : -1;
        return (round - fromScreen + side * CLEAR_OF_SCREEN_DEG + 360) % 360;
    }

    /**
     * @param bearing in degrees, from 0 up to 360
     * @return how far round the ground the bearing is from the nearer sight screen, which are at 0 and 180: more
     * than nothing if it's clockwise of the screen
     */
    private static double fromScreen(double bearing) {
        return ((bearing + 90) % 180) - 90;
    }

    /**
     * The side runs in from all about to stand in two rows facing the middle, the captain in front with the trophy.
     */
    private static List<Track> gathering(int rope, double bearing, SplittableRandom random) {
        Frame frame = new Frame(bearing, rope - GATHER_INSIDE_ROPE_M);
        List<Track> tracks = new ArrayList<>();
        // The captain walks out from the stand's side, where the trophy was presented, to the front of the side
        Vec front = frame.at(0, -1.3);
        tracks.add(new Track(actor(1), List.of(key(0, frame.at(0.4, 3.2)), key(1_900, front))));
        for (int i = 1; i < SQUAD; i++) {
            // Four beside the captain and six behind, a little unevenly, as people stand
            boolean frontRow = i <= 4;
            double across = frontRow ? (i <= 2 ? i - 3 : i - 2) * 1.25 : (i - 7.5) * 1.2;
            Vec place = frame.at(across + random.nextDouble(-0.15, 0.15),
                    (frontRow ? 0 : 1.1) + random.nextDouble(-0.12, 0.12));
            // They come from the middle's side and from either hand, never through where the crowd is
            double from = random.nextDouble(-1.3, 1.3);
            // Near enough to be there, at a run, before the trophy goes up
            double far = random.nextDouble(4, 8.5);
            Vec start = frame.at(across + Math.sin(from) * far, -Math.cos(from) * far - 1);
            int sets = random.nextInt(0, 150);
            int arrives = sets + (int) Math.round(start.groundDistanceTo(place) / random.nextDouble(4.8, 5.6) * 1_000);
            tracks.add(new Track(actor(i + 1), List.of(key(0, start), key(sets, start), key(arrives, place))));
        }
        return tracks;
    }

    /**
     * The side jogs along the rope in a loose bunch, and stops before the middle of the stand.
     */
    private static List<Track> lap(int rope, double bearing, SplittableRandom random) {
        double radius = rope - LAP_INSIDE_ROPE_M;
        // Round the ground the way the seed says, unless that would bring them past a sight screen that is near, and
        // far enough to be jogging for the whole of the first shot
        double fromScreen = fromScreen(Math.toDegrees(bearing));
        boolean seeded = random.nextBoolean();
        int way = Math.abs(fromScreen) < SCREEN_NEAR_DEG ? (fromScreen > 0 ? -1 : 1) : seeded ? 1 : -1;
        double sweep = LAP_SPEED * LAP_ENDS_MS / 1_000 / radius;
        List<Track> tracks = new ArrayList<>();
        for (int i = 0; i < SQUAD; i++) {
            // The captain leads, and the rest are strung out behind over ten metres or so, two or three abreast
            double behind = i == 0 ? 0 : (0.9 * i + random.nextDouble(-0.3, 0.3)) / radius;
            double inside = i == 0 ? 0 : (i % 3 - 1) * 1.1 + random.nextDouble(-0.25, 0.25);
            List<Keyframe> keys = new ArrayList<>();
            int steps = 8;
            for (int step = 0; step <= steps; step++) {
                double gone = (double) step / steps;
                Frame frame = new Frame(bearing - way * (sweep * (1 - gone) + behind), radius - inside);
                keys.add(key((int) Math.round(LAP_ENDS_MS * gone), frame.at(0, 0)));
            }
            tracks.add(new Track(actor(i + 1), keys));
        }
        return tracks;
    }

    private static Keyframe key(int t, Vec place) {
        return Keyframe.at(t, place.x(), 0, place.z());
    }

    /**
     * A place on the outfield and the two ways from it: out towards the crowd, and across, to the right of someone
     * looking out at them.
     *
     * @param bearing in radians round the ground, 0 being towards {@code +z}
     * @param radius  how far from the middle of the pitch
     */
    private record Frame(double bearing, double radius) {

        /**
         * @return the place so far across and so far out towards the crowd from here
         */
        Vec at(double across, double out) {
            double sin = Math.sin(bearing);
            double cos = Math.cos(bearing);
            return Vec.onGround((radius + out) * sin + across * cos, (radius + out) * cos - across * sin);
        }
    }
}
