package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Blow;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Pace;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Stroke;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleToIntFunction;

/**
 * The ball's path through a moment, and when each thing happens to it. What the engine modelled is kept: where it
 * pitched, how far it swung, how far it moved off the pitch, how it bounced, and where the shot went. What it didn't
 * (how high the ball was, and exactly where it passed the batter) is fitted to the result, so a ball that bowled the
 * batter hits the stumps, and one that hurt them hits them.
 *
 * @param stroke       what the batter did
 * @param correctionCm how far across the ball had to be moved from where its saved movement took it, for it to arrive
 *                     where the result needs it; 0 if it would have anyway
 * @param ends         where on the ground the ball ends up, or leaves the field
 * @param running      the batters' running, or {@code null} if they stay where they are
 * @param relay        the fielding of a ball that a fielder picks up, or {@code null} if nobody is shown to
 */
record Flight(BallPath path, Timeline timeline, Stroke stroke, double correctionCm, Vec ends, Running running,
              Relay relay) {

    /**
     * The batters' running between the wickets. They set off together and turn together, so one of these says where
     * both are.
     *
     * @param startMs   when they set off
     * @param runMs     how long a run takes them at their pace between the wickets, without the pulling up and turning
     * @param completed how many runs they finish
     * @param shortM    how far short of the crease they are when the wicket is broken on a run they don't finish, or
     *                  negative if they finish every run they start
     */
    record Running(int startMs, double runMs, int completed, double shortM) {

        /** How far from the middle a batter turns: with the body short of the crease and the bat grounded over it. */
        static final double TURN_Z = Vec.CREASE_Z - 0.3;

        /** How far a batter runs for one run. */
        static final double RUN_M = 2 * TURN_Z;

        /**
         * How far from a turn the batters begin to pull up for it, and how far past it they are still getting into
         * their stride, both at half their pace: nobody goes from a sprint one way to a sprint the other at once.
         */
        static final double PULLS_UP_M = 1.2;

        /** How long they are at the crease as they turn for another run. */
        static final int TURNING_MS = 200;

        /** What pulling up adds to a run, as a part of a run's time, and getting under way again after a turn. */
        private static final double PULLING_UP = PULLS_UP_M / RUN_M;

        boolean cutShort() {
            return shortM >= 0;
        }

        /**
         * @return how long it takes to cover {@link #PULLS_UP_M} at half pace
         */
        int pullingUpMs() {
            return (int) Math.round(2 * PULLING_UP * runMs);
        }

        /**
         * @return when they finish that many runs
         */
        int turnMs(int runs) {
            return startMs + (runs - 1) * TURNING_MS + (int) Math.round(runMs * pace(runs, runs - 1));
        }

        /**
         * @return when they set off again after that many runs, if they run another
         */
        int leavesMs(int runs) {
            return turnMs(runs) + TURNING_MS;
        }

        /**
         * @return how many runs' time at full pace some finished runs take, with so many turns between them
         */
        private static double pace(int finished, int turns) {
            return finished * (1 + PULLING_UP) + turns * PULLING_UP;
        }

        /**
         * @return how many runs' time at full pace it is from setting off until the wicket is broken on a run that is
         * cut short after some finished ones, which doesn't count the {@link #TURNING_MS} of each turn
         */
        static double untilBroken(int completed, double shortM) {
            return pace(completed, completed) + partOf(shortM);
        }

        int doneMs() {
            return turnMs(completed);
        }

        /**
         * @return how much of a run's time has gone when a batter is that far short of the crease
         */
        static double partOf(double shortM) {
            return (Vec.CREASE_Z + TURN_Z - shortM) / RUN_M;
        }
    }

    /**
     * @param gatherMs when the fielder picks the ball up
     * @param throwMs  when they let it go, or -1 if they keep it
     */
    record Relay(int gatherMs, int throwMs) {

        boolean thrown() {
            return throwMs >= 0;
        }
    }

    /**
     * How a ball played for less than a boundary is picked up by whoever fields it. It's fitted to the runs the
     * batters made off it, as a run out's is to its own: nobody was run out, so the ball is never in a hand long before
     * the batters are home, and never at the stumps before they are.
     *
     * @param stopsMs  when the ball stops if nobody gets to it first, which is later than it was hit to where the
     *                 runs need it slower
     * @param atMs     when the fielder picks it up
     * @param at       where they do
     * @param shown    whether they do while the moment is still watched. One who is still chasing it when the batters
     *                 are home and it has stopped is left to it, as every fielder was before any was shown to pick a
     *                 ball up
     * @param thrownMs when they throw it in, or -1 if they keep it: a ball with no run to stop, one that could only
     *                 come in well after the runs, and one that isn't shown being picked up
     */
    record Gather(int stopsMs, int atMs, Vec at, boolean shown, int thrownMs) {

        /** When a ball that is kept is thrown, which is never. */
        private static final int KEPT = -1;

        /** When a ball along the ground is cut off that stops, or is past the fielder, before they can get to it. */
        private static final int NOT_CUT_OFF = -1;

        boolean thrown() {
            return thrownMs != KEPT;
        }

        /**
         * @return when a ball that is thrown in is taken at the stumps
         */
        int takenMs() {
            return thrownMs + throwMs(at);
        }

        /**
         * @param aerial   whether the ball is hit in the air
         * @param met      where the bat met it
         * @param stops    where it was hit to
         * @param stands   where the fielder stands
         * @param arriveMs when the bat met it
         * @param running  the batters' running, or {@code null} if they don't run
         */
        static Gather of(boolean aerial, Vec met, Vec stops, Vec stands, int arriveMs, Running running) {
            double metres = met.groundDistanceTo(stops);
            int ballMs = aerial ? Math.max(SHORTEST_CARRY_MS, ms(Leg.hangTime(metres, PLAYED_LOFT)))
                    : Math.max(SHORTEST_ROLL_MS, ms(metres / PLAYED_METRES_A_SECOND));
            int seesMs = arriveMs + REACTION_MS;
            // The fielder comes in to a ball along the ground and cuts it off where they first can
            Leg rolls = Leg.roll(arriveMs, arriveMs + ballMs, met, stops);
            int gatherMs = aerial ? NOT_CUT_OFF : cutOffMs(rolls, stands, seesMs);
            Vec fielded = gatherMs == NOT_CUT_OFF ? stops : rolls.at(gatherMs).atHeight(Vec.BALL_RADIUS);
            if (gatherMs != NOT_CUT_OFF && running != null
                    && heldMs(fielded, gatherMs, running) > HELD_AT_MOST_MS) {
                // Had it been cut off as early as that they wouldn't have run as many: it got past
                gatherMs = NOT_CUT_OFF;
                fielded = stops;
            }
            if (gatherMs == NOT_CUT_OFF) {
                // One in the air, or past them, they get to where it comes down or stops
                gatherMs = Math.max(arriveMs + ballMs,
                        seesMs + ms(stands.groundDistanceTo(stops) / CHASE_METRES_A_SECOND));
                int spareMs = running == null ? 0 : heldMs(stops, gatherMs, running) - HELD_AT_MOST_MS;
                if (spareMs > 0) {
                    // Nor would they have run as many with the ball in a hand that soon: it wasn't hit so hard, and
                    // the fielder was slower to it. One in the air comes down when it comes down, so only its
                    // fielder is slower
                    gatherMs += spareMs;
                    ballMs = aerial ? ballMs : Math.min(ballMs * 2, ballMs + spareMs);
                }
            }
            int stopsMs = arriveMs + ballMs;
            int watchedMs = Math.max(stopsMs + PLAYED_TAIL_MS, running == null ? 0 : running.doneMs() + RUN_SEEN_MS);
            boolean shown = gatherMs + PICKED_UP_SEEN_MS <= watchedMs;
            // With no run there is nothing to stop
            if (!shown || running == null) {
                return new Gather(stopsMs, gatherMs, fielded, shown, KEPT);
            }
            // One who has it early holds on to it until it can't get there before the batters are home, and a throw
            // that could only come in well after the runs isn't one anybody waits for
            int heldMs = heldMs(fielded, gatherMs, running);
            boolean tooLate = heldMs < -LATEST_THROW_MS;
            return new Gather(stopsMs, gatherMs, fielded, true,
                    tooLate ? KEPT : gatherMs + PICK_UP_MS + Math.max(0, heldMs));
        }
    }

    /**
     * When things happen, in milliseconds from the start of the script.
     *
     * @param pitchMs when the ball pitches, or -1 if it reaches the batter on the full
     * @param batMs   when it reaches the batter
     * @param eventMs when what the moment is about happens: the stumps are hit, the catch is taken, the rope is
     *                reached, or a ball that did none of those gets to where it was going
     * @param endMs   when the script ends
     */
    record Timeline(int releaseMs, int pitchMs, int batMs, int eventMs, int endMs) {

        boolean pitched() {
            return pitchMs >= 0;
        }
    }

    static final double MPH_TO_METRES_A_SECOND = 0.44704;

    /** How much further a ball put down in the field comes back out than an edge put down carries on. */
    private static final double POPS_OUT = 1.8;

    /** How much of its speed a ball keeps off the pitch. */
    static final double KEPT_OFF_PITCH = 0.85;

    /** A ball landing nearer than this to where it's met hasn't room to bounce, so it's met on the full. */
    static final double ROOM_TO_BOUNCE_M = 0.3;

    /** How far either side of middle a ball passing the stumps has to be for a leave or a miss not to bowl the batter. */
    private static final double CLEAR_OF_STUMPS_M = 0.22;
    private static final double ABOVE_STUMPS_M = 0.8;

    /** The fastest a fielder can cover the ground to a catch. */
    private static final double SPRINT_METRES_A_SECOND = 7;

    /** How fast a fielder gets to a ball on the ground, and how long they take to see where it's going. */
    private static final double CHASE_METRES_A_SECOND = 6.5;
    private static final int REACTION_MS = 250;

    /** How long the batters take to set off once the ball is hit. */
    private static final int RUN_STARTS_MS = 150;

    /** How long a run takes batters who aren't being hurried. */
    private static final int RUN_MS = 3_000;

    /** The quickest and the slowest that batters can be shown to run one. */
    private static final int QUICKEST_RUN_MS = 2_700;
    private static final int SLOWEST_RUN_MS = 3_400;

    /** A throw's speed, how long the ball takes to get from the grass to the hand, and from a hand to the bails. */
    private static final double THROW_METRES_A_SECOND = 26;
    private static final int PICK_UP_MS = 350;
    static final int BREAK_MS = 200;

    /**
     * How high the hand is that a ball is thrown from, and how high and how far in front of them the keeper takes a
     * throw that nobody is run out by.
     */
    private static final double THROWN_FROM_M = 1.3;
    private static final double TAKEN_AT_M = 1;
    private static final double TAKEN_IN_FRONT_M = 0.4;

    /**
     * How long after the batters are home a throw that nobody was run out by gets to the stumps, and how much later
     * than that one may come in and still be shown.
     */
    private static final int HOME_FIRST_MS = 100;
    private static final int LATEST_THROW_MS = 600;

    /** The longest a fielder is shown with the ball in their hand before they throw it in. */
    private static final int HELD_AT_MOST_MS = 900;

    /** How long a ball that was only played is watched for after it's done with, and the batters after their last run. */
    private static final int PLAYED_TAIL_MS = 500;
    private static final int RUN_SEEN_MS = 400;

    /** How long before a played ball stops being watched it has to be picked up, for the picking up to be shown. */
    private static final int PICKED_UP_SEEN_MS = 300;

    /** The least time a played ball is in the air, or along the ground, and a throw in the air, however short. */
    private static final int SHORTEST_CARRY_MS = 250;
    private static final int SHORTEST_ROLL_MS = 400;
    private static final int SHORTEST_THROW_MS = 250;

    /** How fast a ball that is only played goes along the ground, and how steeply one in the air is hit, in degrees. */
    private static final double PLAYED_METRES_A_SECOND = 14;
    private static final double PLAYED_LOFT = 25;

    /** As far as a ball that's fielded can have gone, which is short of the rope. */
    private static final int FIELDED_REACH = 96;

    /**
     * How long a boundary goes on after the rope, for the umpire to signal it: the arms take a third of a second to go up,
     * and a four is waved across and back in most of another.
     */
    private static final int SIGNAL_SEEN_MS = Cues.BOUNDARY_SIGNALLED_MS + 950;

    private static final double BAILS_M = 0.7;

    /** How far in front of the crease the bat is played at a ball that goes on to bowl the batter. */
    private static final double BEATEN_IN_FRONT_M = 0.5;

    /** How far down the pitch from the crease a batter who is stumped has come to meet the ball. */
    static final double DOWN_THE_PITCH_M = 0.9;

    /**
     * Where a ball hits a batter it hurts, from where they stand: how far towards the bowler, how far towards the off
     * side and how high. The helmet is that of a batter ducking, which the tallest and the shortest can both get down
     * or up to, and so are the ribs. The page stands the batter so that the ball finds them.
     */
    private static final double HELMET_IN_FRONT_M = 0.1;
    private static final double HELMET_TO_OFF_M = 0.3;
    private static final double HELMET_M = 1.4;
    private static final double RIBS_IN_FRONT_M = 0.15;
    private static final double RIBS_TO_OFF_M = 0.05;
    private static final double RIBS_M = 1.08;

    /** How low and how high the hands are on a bat that is played at the ball, which is where a rap on the gloves is. */
    private static final double LOWEST_HANDS_M = 0.8;
    private static final double HIGHEST_HANDS_M = 1.2;

    /**
     * Where the ball has to be as it reaches the batter.
     *
     * @param z           how far down the pitch it's met
     * @param offMin      the least it can be towards the off side of middle, in metres, and {@code offMax} the most
     * @param missStumps  whether it has to stay clear of the stumps instead, as a ball left or missed does
     */
    private record Window(double z, double offMin, double offMax, double yMin, double yMax, boolean missStumps) {

        double fitX(double x, double y, int offSign) {
            if (!missStumps) {
                return offSign * Math.clamp(x * offSign, offMin, offMax);
            }
            if (Math.abs(x) >= CLEAR_OF_STUMPS_M || y >= ABOVE_STUMPS_M) {
                return x;
            }
            // It goes past on the side it was already on, and a ball dead on middle goes past the off stump
            return x == 0 ? offSign * CLEAR_OF_STUMPS_M : Math.signum(x) * CLEAR_OF_STUMPS_M;
        }
    }

    /**
     * @param appealed whether the fielding side appealed, when the batter can't have left it alone
     * @param blow     where the ball hits the batter, if it hurts them, which a {@link Scene.Struck} always has
     */
    static Flight of(Trajectory trajectory, int speedInMph, boolean appealed, BowlingAction action, Scene scene,
                     Shot shot, Outfield outfield, Cast cast, Optional<Blow> blow) {
        // A slower ball is slower to the eye too, though its length is judged by the bowler's usual speed as ever
        double speed = speedInMph * trajectory.variation().kind().pace() * MPH_TO_METRES_A_SECOND;
        int off = outfield.offSign();
        Vec release = action.release();
        // A spot's line is positive towards the bowler's right, which looking down +z with y up is -x
        Vec landing = new Vec(-trajectory.landed().lineCm() / 100, Vec.BALL_RADIUS,
                Vec.STUMPS_Z - trajectory.landed().fromStumpsM());
        double swing = -trajectory.swingCm() / 100;
        Length length = Length.of(trajectory.landed(), speedInMph);
        boolean unplayed = scene instanceof Scene.Played && shot.nowhere();
        // A ball the bat doesn't touch goes through to the keeper
        boolean through = unplayed || scene instanceof Scene.Stumped || scene instanceof Scene.HitWicket;
        // A batter hit on the helmet has flinched from it, whatever became of the ball; one rapped on the gloves was
        // playing the stroke
        Stroke hit = unplayed ? null : blow.filter(where -> where != Blow.HAND).isPresent() ? Stroke.FLINCH
                : Strokes.of(scene, shot, length, action.pace() == Pace.SPIN);
        Window reach = window(scene, shot, hit);
        Window window = blow.map(where -> onTheBatter(where, reach, cast.place(Cast.STRIKER), off)).orElse(reach);

        boolean bounced = trajectory.landed().fromStumpsM() > 0 && landing.z() < window.z() - ROOM_TO_BOUNCE_M;
        // As the engine judges it: a ball that bounced has moved by its deviation when it reaches the batter
        double naturalX = bounced ? landing.x() - trajectory.deviationCm() / 100 : landing.x();
        double naturalY = bounced
                ? Vec.BALL_RADIUS + rise(speedInMph, trajectory.bounce()) * (window.z() - landing.z())
                : onTheFull(release, landing, window.z(), speed);
        double x = window.fitX(naturalX, naturalY, off);
        Vec met = new Vec(x, Math.clamp(naturalY, window.yMin(), window.yMax()), window.z());
        double correctionCm = Math.abs(x - naturalX) * 100;

        // A ball left or missed carries on past where it's judged, in the same line, into the keeper's gloves
        Vec from = bounced ? landing : release;
        Vec arrives = through ? gloves(from, met, cast.place(Cast.KEEPER).z()) : met;
        List<Leg> legs = new ArrayList<>();
        int releaseMs = action.releaseMs();
        int pitchMs = -1;
        int arriveMs;
        if (bounced) {
            pitchMs = releaseMs + ms((landing.z() - release.z()) / speed);
            legs.add(new Leg(Leg.Kind.FLIGHT, releaseMs, pitchMs, release, landing, swing));
            arriveMs = pitchMs + ms((arrives.z() - landing.z()) / (speed * KEPT_OFF_PITCH));
            legs.add(Leg.flight(pitchMs, arriveMs, landing, arrives));
        } else {
            arriveMs = releaseMs + ms((arrives.z() - release.z()) / speed);
            legs.add(new Leg(Leg.Kind.FLIGHT, releaseMs, arriveMs, release, arrives, swing));
        }

        int batMs = arriveMs;
        int eventMs = arriveMs;
        Stroke stroke = hit;
        Vec ends = arrives;
        Running running = null;
        Relay relay = null;
        int tailMs;
        // When a ball that goes through passes a place down the pitch
        int legFromMs = bounced ? pitchMs : releaseMs;
        int legMs = arriveMs - legFromMs;
        DoubleToIntFunction passes = z -> legFromMs
                + (int) Math.round(legMs * Math.clamp((z - from.z()) / (arrives.z() - from.z()), 0, 1));
        switch (scene) {
            case Scene.Bowled _ -> {
                // The bat is played as the ball passes it, in front of the crease, and not as it hits the stumps
                // behind the batter, where no bat is ever swung
                batMs = passes.applyAsInt(Vec.CREASE_Z - BEATEN_IN_FRONT_M);
                // Off the stumps it drops behind them
                double side = met.x() < 0 ? -1 : 1;
                legs.add(Leg.flight(arriveMs, arriveMs + 500, met,
                        new Vec(met.x() + side * 0.25, Vec.BALL_RADIUS, Vec.STUMPS_Z + 2.2)));
                tailMs = 1_500;
            }
            case Scene.Lbw _, Scene.Pad _ -> {
                // Off the pad it drops in front of the batter
                legs.add(Leg.flight(arriveMs, arriveMs + 450, met,
                        new Vec(met.x() + off * 0.35, Vec.BALL_RADIUS, met.z() - 0.5)));
                tailMs = 2_200;
            }
            case Scene.Caught caught -> {
                Vec hands = caught.hands();
                eventMs = arriveMs + carryMs(met, hands, caught.edge(), caught.catcher(), speed, action, cast);
                legs.add(Leg.flight(arriveMs, eventMs, met, hands));
                ends = hands;
                tailMs = 1_500;
            }
            case Scene.Dropped dropped -> {
                Vec hands = dropped.hands();
                eventMs = arriveMs + carryMs(met, hands, dropped.edge(), dropped.catcher(), speed, action, cast);
                legs.add(Leg.flight(arriveMs, eventMs, met, hands));
                // Out of the hands and on to the grass: an edge a little further the way it was going, and one to the
                // field back out in front of the catcher, who would otherwise hide it from the camera
                double carry = Math.max(0.1, met.groundDistanceTo(hands));
                double way = dropped.edge() ? 1 : -POPS_OUT;
                Vec down = met.towards(hands, 1 + way * 0.5 / carry).atHeight(Vec.BALL_RADIUS);
                legs.add(Leg.flight(eventMs, eventMs + 450, hands, down));
                legs.add(Leg.roll(eventMs + 450, eventMs + 1_100, down,
                        met.towards(hands, 1 + way * 1.3 / carry).atHeight(Vec.BALL_RADIUS)));
                ends = down.atHeight(0);
                tailMs = 1_500;
            }
            case Scene.Stumped stumped -> {
                batMs = passes.applyAsInt(met.z());
                if (stumped.taken()) {
                    // The gloves take it to the bails
                    Vec bails = new Vec(Math.clamp(arrives.x() * 0.3, -0.1, 0.1), BAILS_M, Vec.STUMPS_Z + 0.04);
                    eventMs = arriveMs + BREAK_MS;
                    legs.add(Leg.flight(arriveMs, eventMs, arrives, bails));
                    ends = bails;
                    tailMs = 2_300;
                } else {
                    // It bursts through the gloves and drops behind the keeper
                    double side = arrives.x() < 0 ? -1 : 1;
                    legs.add(Leg.flight(arriveMs, arriveMs + 420, arrives,
                            new Vec(arrives.x() + side * 0.4, Vec.BALL_RADIUS, arrives.z() + 0.6)));
                    tailMs = 2_100;
                }
            }
            case Scene.HitWicket _ -> {
                // The batter is back on the stumps as it passes them
                batMs = passes.applyAsInt(Vec.STUMPS_Z - 0.35);
                eventMs = Math.min(batMs + 60, arriveMs);
                tailMs = 1_700;
            }
            case Scene.Struck _ -> {
                // Off the helmet it loops away behind square on the off side, where no part of the batter is, and off
                // the body it drops at their feet
                boolean helmet = blow.orElseThrow() == Blow.HEAD;
                Vec down = new Vec(met.x() + off * (helmet ? 1.6 : 0.35), Vec.BALL_RADIUS,
                        met.z() + (helmet ? 1.2 : -0.45));
                int downMs = arriveMs + (helmet ? 650 : 450);
                legs.add(Leg.flight(arriveMs, downMs, met, down));
                legs.add(Leg.roll(downMs, downMs + 600, down, met.towards(down, 1.4).atHeight(Vec.BALL_RADIUS)));
                ends = down.atHeight(0);
                tailMs = 1_000;
            }
            case Scene.RunOut runOut -> {
                Vec stops = outfield.spot(shot.angle(), Math.min(shot.reach(), FIELDED_REACH))
                        .atHeight(Vec.BALL_RADIUS);
                double metres = met.groundDistanceTo(stops);
                int ballMs = shot.aerial() ? Math.max(SHORTEST_CARRY_MS, ms(Leg.hangTime(metres, PLAYED_LOFT)))
                        : Math.max(SHORTEST_ROLL_MS, ms(metres / PLAYED_METRES_A_SECOND));
                int fielderMs = REACTION_MS
                        + ms(cast.place(runOut.fielder()).groundDistanceTo(stops) / CHASE_METRES_A_SECOND);
                boolean direct = runOut.breaker() == null;
                int end = runOut.endSign();
                Vec hand = stops.atHeight(1.3);
                Vec bails = new Vec(0, direct ? 0.45 : BAILS_M, end * (Vec.STUMPS_Z + (direct ? 0 : 0.04)));
                // Whoever is at the stumps takes it just behind them
                Vec taken = new Vec(0.2, 1, end * (Vec.STUMPS_Z + 0.5));
                Vec target = direct ? bails : taken;
                int throwMs = Math.max(SHORTEST_THROW_MS, ms(hand.groundDistanceTo(target) / THROW_METRES_A_SECOND));
                int handlingMs = PICK_UP_MS + throwMs + (direct ? 0 : BREAK_MS);
                int startMs = arriveMs + RUN_STARTS_MS;
                int gatherMs = arriveMs + Math.max(ballMs, fielderMs);
                // The batters are that far short when the wicket is broken, so how fast they ran follows from how
                // long the fielding took
                double runs = Running.untilBroken(runOut.completed(), runOut.shortM());
                int turningMs = runOut.completed() * Running.TURNING_MS;
                double runMs = (gatherMs + handlingMs - turningMs - startMs) / runs;
                int heldMs = 0;
                if (runMs > SLOWEST_RUN_MS) {
                    // Nobody runs that slowly: they hesitated before setting off
                    runMs = SLOWEST_RUN_MS;
                    startMs = gatherMs + handlingMs - turningMs - (int) Math.round(runs * runMs);
                } else if (runMs < QUICKEST_RUN_MS) {
                    // Nor that fast: whoever had the ball held it until they took on another run, and if that isn't
                    // long enough the ball wasn't hit so hard, and the fielder was slower to it
                    runMs = QUICKEST_RUN_MS;
                    int spareMs = startMs + turningMs + (int) Math.round(runs * runMs) - handlingMs - gatherMs;
                    heldMs = runOut.completed() == 0 ? 0 : Math.min(spareMs, HELD_AT_MOST_MS);
                    spareMs -= heldMs;
                    gatherMs += spareMs;
                    ballMs = shot.aerial() ? ballMs : Math.min(ballMs * 2, ballMs + spareMs);
                }
                int stopsMs = arriveMs + ballMs;
                legs.add(shot.aerial() ? Leg.flight(arriveMs, stopsMs, met, stops)
                        : Leg.roll(arriveMs, stopsMs, met, stops));
                if (stopsMs < gatherMs) {
                    legs.add(Leg.roll(stopsMs, gatherMs, stops, stops));
                }
                int inHandMs = gatherMs + PICK_UP_MS;
                int thrownMs = inHandMs + heldMs;
                legs.add(Leg.flight(gatherMs, inHandMs, stops, hand));
                if (heldMs > 0) {
                    legs.add(Leg.roll(inHandMs, thrownMs, hand, hand));
                }
                eventMs = thrownMs + throwMs;
                legs.add(Leg.flight(thrownMs, eventMs, hand, target));
                if (direct) {
                    // Off the stumps it runs on a little
                    legs.add(Leg.flight(eventMs, eventMs + 450, bails,
                            hand.towards(bails, 1 + 1.2 / hand.groundDistanceTo(bails)).atHeight(Vec.BALL_RADIUS)));
                } else {
                    legs.add(Leg.flight(eventMs, eventMs + BREAK_MS, taken, bails));
                    eventMs += BREAK_MS;
                }
                running = new Running(startMs, runMs, runOut.completed(), runOut.shortM());
                relay = new Relay(gatherMs, thrownMs);
                ends = bails.atHeight(0);
                tailMs = 1_600;
            }
            case Scene.Boundary boundary when boundary.six() -> {
                Vec lands = outfield.spot(shot.angle(), shot.reach()).atHeight(Vec.BALL_RADIUS);
                int landMs = arriveMs + ms(Leg.hangTime(met.groundDistanceTo(lands), 30));
                legs.add(Leg.flight(arriveMs, landMs, met, lands));
                double overRope = overRope(met, lands, outfield.ropeM(lands));
                eventMs = arriveMs + (int) Math.round((landMs - arriveMs) * overRope);
                // It bounces once among the seats
                legs.add(Leg.flight(landMs, landMs + 400, lands, met.towards(lands, 1.03).atHeight(Vec.BALL_RADIUS)));
                ends = met.towards(lands, overRope).atHeight(0);
                tailMs = SIGNAL_SEEN_MS;
            }
            case Scene.Boundary _ -> {
                Vec rope = outfield.spot(shot.angle(), 100).atHeight(Vec.BALL_RADIUS);
                double metres = met.groundDistanceTo(rope);
                if (shot.aerial()) {
                    // Over the infield, and one bounce before the rope
                    Vec bounces = met.towards(rope, 0.72).atHeight(Vec.BALL_RADIUS);
                    int bounceMs = arriveMs + ms(Leg.hangTime(metres * 0.72, 20));
                    eventMs = bounceMs + ms(metres * 0.28 / 22);
                    legs.add(Leg.flight(arriveMs, bounceMs, met, bounces));
                    legs.add(Leg.flight(bounceMs, eventMs, bounces, rope));
                } else {
                    eventMs = arriveMs + ms(metres / 22);
                    legs.add(Leg.roll(arriveMs, eventMs, met, rope));
                }
                // It dies against the boards
                legs.add(Leg.roll(eventMs, eventMs + 500, rope, met.towards(rope, 1 + 1.5 / metres)
                        .atHeight(Vec.BALL_RADIUS)));
                ends = rope.atHeight(0);
                tailMs = SIGNAL_SEEN_MS;
            }
            case Scene.Played _ when through -> {
                // The batter plays, or doesn't, as it passes the crease
                batMs = passes.applyAsInt(Vec.CREASE_Z);
                stroke = appealed || met.x() * off <= 0.25 ? Stroke.MISS : Stroke.LEAVE;
                tailMs = 500;
            }
            case Scene.Played played -> {
                if (played.runs() > 0) {
                    running = new Running(arriveMs + RUN_STARTS_MS, RUN_MS, played.runs(), -1);
                }
                Vec stops = outfield.spot(shot.angle(), shot.reach()).atHeight(Vec.BALL_RADIUS);
                Gather gather = Gather.of(shot.aerial(), met, stops, cast.place(played.fielder()), arriveMs,
                        running);
                int stopsMs = gather.stopsMs();
                int gatherMs = gather.atMs();
                if (gather.shown() && gatherMs < stopsMs) {
                    // A roll is still going at half its speed as it ends, which is how a ball is met
                    legs.add(Leg.roll(arriveMs, gatherMs, met, gather.at()));
                } else {
                    legs.add(shot.aerial() ? Leg.flight(arriveMs, stopsMs, met, stops)
                            : Leg.roll(arriveMs, stopsMs, met, stops));
                }
                if (gather.shown()) {
                    if (stopsMs < gatherMs) {
                        legs.add(Leg.roll(stopsMs, gatherMs, stops, stops));
                    }
                    if (gather.thrown()) {
                        thrownIn(legs, gather);
                    }
                    relay = new Relay(gatherMs, gather.thrownMs());
                    eventMs = gatherMs;
                    ends = gather.at().atHeight(0);
                } else {
                    eventMs = stopsMs;
                    ends = stops.atHeight(0);
                }
                tailMs = PLAYED_TAIL_MS;
            }
        }
        BallPath path = new BallPath(legs);
        int endMs = Math.max(path.toMs() + 300, eventMs + tailMs);
        if (running != null && !running.cutShort()) {
            endMs = Math.max(endMs, running.doneMs() + RUN_SEEN_MS);
        }
        return new Flight(path, new Timeline(releaseMs, pitchMs, batMs, eventMs, endMs), stroke, correctionCm, ends,
                running, relay);
    }

    /**
     * @param roll   the ball along the ground off the bat, to where it would stop if nobody got to it
     * @param from   where the fielder stands
     * @param seesMs when they set off
     * @return when the fielder can first be where the ball is while it's still rolling, or
     * {@link Gather#NOT_CUT_OFF} if it stops first
     */
    private static int cutOffMs(Leg roll, Vec from, int seesMs) {
        for (int at = seesMs + BallPath.SAMPLE_MS; at < roll.toMs(); at += BallPath.SAMPLE_MS) {
            if (from.groundDistanceTo(roll.at(at)) <= CHASE_METRES_A_SECOND * (at - seesMs) / 1_000) {
                return at;
            }
        }
        return Gather.NOT_CUT_OFF;
    }

    /** Where the keeper takes a throw from there: in front of them, on the side it comes from. */
    private static Vec takenFrom(Vec fielded) {
        Vec keeper = Movement.KEEPER_AT_THE_STUMPS;
        return keeper.towards(fielded, Math.min(1, TAKEN_IN_FRONT_M / keeper.groundDistanceTo(fielded)))
                .atHeight(TAKEN_AT_M);
    }

    /** How long a throw in from there is in the air. */
    private static int throwMs(Vec fielded) {
        return Math.max(SHORTEST_THROW_MS,
                ms(fielded.atHeight(THROWN_FROM_M).groundDistanceTo(takenFrom(fielded)) / THROW_METRES_A_SECOND));
    }

    /**
     * @return how long a fielder who gathers the ball there and then has it in their hand before they can throw it in,
     * which is when it would get there once the batters are home. Less than nothing for one who is later than that
     */
    private static int heldMs(Vec fielded, int gatherMs, Running running) {
        return running.doneMs() + HOME_FIRST_MS - throwMs(fielded) - gatherMs - PICK_UP_MS;
    }

    /**
     * Adds the throwing in of a ball that has been fielded and isn't kept: up into the hand, held there for as long as
     * it has to be, and in to the keeper's stumps.
     */
    private static void thrownIn(List<Leg> legs, Gather gather) {
        Vec fielded = gather.at();
        Vec hand = fielded.atHeight(THROWN_FROM_M);
        int inHandMs = gather.atMs() + PICK_UP_MS;
        int thrownMs = gather.thrownMs();
        legs.add(Leg.flight(gather.atMs(), inHandMs, fielded, hand));
        if (thrownMs > inHandMs) {
            legs.add(Leg.roll(inHandMs, thrownMs, hand, hand));
        }
        legs.add(Leg.flight(thrownMs, gather.takenMs(), hand, takenFrom(fielded)));
    }

    /**
     * @return how long the ball takes from the bat to the hands. An edge flies flat and fast, and anything else is
     * hit up; either way the catcher has to get there
     */
    private static int carryMs(Vec met, Vec hands, boolean edge, String catcher, double speed, BowlingAction action,
                               Cast cast) {
        double carry = met.groundDistanceTo(hands);
        Vec catcherFrom = catcher.equals(Cast.BOWLER) ? action.crease() : cast.place(catcher);
        double seconds = Math.max(edge ? carry / (speed * 0.7) : Leg.hangTime(carry, 35),
                catcherFrom.groundDistanceTo(hands) / SPRINT_METRES_A_SECOND);
        return Math.max(250, ms(seconds));
    }

    private static Window window(Scene scene, Shot shot, Stroke hit) {
        return switch (scene) {
            case Scene.Bowled _ -> new Window(Vec.STUMPS_Z, -0.09, 0.09, 0.1, 0.62, false);
            case Scene.Lbw _ -> new Window(Vec.STUMPS_Z - 0.95, -0.09, 0.09, 0.12, 0.5, false);
            // Exactly where the ball-tracking has it, which was chosen to give the review's verdict
            case Scene.Pad pad -> new Window(pad.impact().z(), pad.offM(), pad.offM(), pad.impact().y(),
                    pad.impact().y(), false);
            case Scene.Caught caught when caught.edge() -> edged(shot);
            case Scene.Dropped dropped when dropped.edge() -> edged(shot);
            case Scene.Played _ when hit == null -> new Window(Vec.STUMPS_Z, 0, 0, 0.15, 1.8, true);
            case Scene.HitWicket _ -> new Window(Vec.STUMPS_Z, 0, 0, 0.15, 1.8, true);
            // Past the outside edge of a batter who has come down the pitch, and wide enough to miss the stumps too
            case Scene.Stumped _ -> new Window(Vec.CREASE_Z - DOWN_THE_PITCH_M, 0.2, 0.45, 0.25, 0.9, false);
            // Within the batter's reach, in front of the crease or back in it. A ball that hits the batter is found
            // by the batter instead
            case Scene.Caught _, Scene.Dropped _, Scene.Boundary _, Scene.Played _, Scene.RunOut _, Scene.Struck _ ->
                    new Window(Vec.CREASE_Z + (Strokes.forward(hit) ? -0.45 : 0.45), -0.5, 0.9, 0.2, 1.5, false);
        };
    }

    /**
     * @param played where the ball would have had to be for the stroke
     * @param stance where the striker stands
     * @return where a ball that hurts the batter has to be: at their helmet or their ribs, or for a rap on the gloves
     * where the stroke is played, at the height of the hands
     */
    private static Window onTheBatter(Blow blow, Window played, Vec stance, int off) {
        // A window is measured from middle towards the off side, and the striker stands to leg of middle
        double stands = stance.x() * off;
        return switch (blow) {
            case HEAD -> new Window(stance.z() - HELMET_IN_FRONT_M, stands + HELMET_TO_OFF_M,
                    stands + HELMET_TO_OFF_M, HELMET_M, HELMET_M, false);
            case BODY -> new Window(stance.z() - RIBS_IN_FRONT_M, stands + RIBS_TO_OFF_M, stands + RIBS_TO_OFF_M,
                    RIBS_M, RIBS_M, false);
            // The heights are the hands' own, whatever the stroke: narrowing the stroke's by them could leave nothing
            // of a stroke that is played low
            case HAND -> new Window(played.z(), played.offMin(), played.offMax(), LOWEST_HANDS_M, HIGHEST_HANDS_M,
                    false);
        };
    }

    /**
     * @return where an edge is found: past the outside edge, or for a catch on the leg side the inside one
     */
    private static Window edged(Shot shot) {
        return shot.angle() >= 0 ? new Window(Vec.CREASE_Z - 0.1, 0.12, 0.5, 0.35, 1.3, false)
                : new Window(Vec.CREASE_Z - 0.1, -0.3, -0.05, 0.35, 1.3, false);
    }

    /**
     * @return how far the ball climbs for each metre it travels off the pitch: more for a quick bowler, whose lengths
     * are shorter for it
     */
    static double rise(int speedInMph, Bounce bounce) {
        double pace = Math.clamp((speedInMph - 50) / 35.0, 0, 1);
        double trueRise = 0.07 + 0.04 * pace;
        return switch (bounce) {
            case KEPT_LOW -> trueRise * 0.55;
            case TRUE -> trueRise;
            case STEEP -> trueRise * 1.35;
        };
    }

    /**
     * @return how high a ball that doesn't bounce first is when it gets to {@code z}, on its way to where it would
     * have landed
     */
    static double onTheFull(Vec release, Vec landing, double z, double speed) {
        int flightMs = ms((landing.z() - release.z()) / speed);
        double gone = Math.clamp((z - release.z()) / (landing.z() - release.z()), 0, 1);
        return Leg.flight(0, flightMs, release, landing).at((int) Math.round(flightMs * gone)).y();
    }

    /**
     * @param from   where the ball's last leg started
     * @param passes where it passes the stumps
     * @return where the keeper takes a ball that carries on in that line
     */
    private static Vec gloves(Vec from, Vec passes, double keeperZ) {
        double z = keeperZ - 0.2;
        Vec there = from.towards(passes, (z - from.z()) / (passes.z() - from.z()));
        return new Vec(there.x(), Math.clamp(passes.y() * 0.9, 0.3, 1.3), z);
    }

    /**
     * @return how far along the way from {@code from}, inside the rope, to {@code to}, beyond it, the rope is
     */
    private static double overRope(Vec from, Vec to, double boundaryM) {
        double dx = to.x() - from.x();
        double dz = to.z() - from.z();
        double a = dx * dx + dz * dz;
        double b = 2 * (from.x() * dx + from.z() * dz);
        double c = from.x() * from.x() + from.z() * from.z() - boundaryM * boundaryM;
        return (-b + Math.sqrt(b * b - 4 * a * c)) / (2 * a);
    }

    static int ms(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 1_000));
    }
}
