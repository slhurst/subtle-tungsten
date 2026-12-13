package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Pace;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Stroke;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;

import java.util.ArrayList;
import java.util.List;

/**
 * The ball's path through a moment, and when each thing happens to it. What the engine modelled is kept: where it
 * pitched, how far it swung, how far it moved off the pitch, how it bounced, and where the shot went. What it didn't
 * (how high the ball was, and exactly where it passed the batter) is fitted to the result, so a ball that bowled the
 * batter hits the stumps.
 *
 * @param stroke       what the batter did
 * @param correctionCm how far across the ball had to be moved from where its saved movement took it, for it to arrive
 *                     where the result needs it; 0 if it would have anyway
 * @param ends         where on the ground the ball ends up, or leaves the field
 */
record Flight(BallPath path, Timeline timeline, Stroke stroke, double correctionCm, Vec ends) {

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

    /** How much of its speed a ball keeps off the pitch. */
    static final double KEPT_OFF_PITCH = 0.85;

    /** A ball landing nearer than this to where it's met hasn't room to bounce, so it's met on the full. */
    static final double ROOM_TO_BOUNCE_M = 0.3;

    /** How far either side of middle a ball passing the stumps has to be for a leave or a miss not to bowl the batter. */
    private static final double CLEAR_OF_STUMPS_M = 0.22;
    private static final double ABOVE_STUMPS_M = 0.8;

    /** The fastest a fielder can cover the ground to a catch. */
    private static final double SPRINT_METRES_A_SECOND = 7;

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
     */
    static Flight of(Trajectory trajectory, int speedInMph, boolean appealed, BowlingAction action, Scene scene,
                     Shot shot, Outfield outfield, Cast cast) {
        double speed = speedInMph * MPH_TO_METRES_A_SECOND;
        int off = outfield.offSign();
        Vec release = action.release();
        // A spot's line is positive towards the bowler's right, which looking down +z with y up is -x
        Vec landing = new Vec(-trajectory.landed().lineCm() / 100, Vec.BALL_RADIUS,
                Vec.STUMPS_Z - trajectory.landed().fromStumpsM());
        double swing = -trajectory.swingCm() / 100;
        Length length = Length.of(trajectory.landed(), speedInMph);
        boolean through = scene instanceof Scene.Played && shot.nowhere();
        Stroke hit = through ? null : Strokes.of(scene, shot, length, action.pace() == Pace.SPIN);
        Window window = window(scene, shot, hit);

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
        int tailMs;
        switch (scene) {
            case Scene.Bowled _ -> {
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
                double carry = met.groundDistanceTo(hands);
                Vec catcherFrom = caught.catcher().equals(Cast.BOWLER) ? action.crease()
                        : cast.place(caught.catcher());
                // An edge flies flat and fast, and anything else is hit up; either way the catcher has to get there
                double seconds = Math.max(caught.edge() ? carry / (speed * 0.7) : Leg.hangTime(carry, 35),
                        catcherFrom.groundDistanceTo(hands) / SPRINT_METRES_A_SECOND);
                eventMs = arriveMs + Math.max(250, ms(seconds));
                legs.add(Leg.flight(arriveMs, eventMs, met, hands));
                ends = hands;
                tailMs = 1_500;
            }
            case Scene.Boundary boundary when boundary.six() -> {
                Vec lands = outfield.spot(shot.angle(), shot.reach()).atHeight(Vec.BALL_RADIUS);
                int landMs = arriveMs + ms(Leg.hangTime(met.groundDistanceTo(lands), 30));
                legs.add(Leg.flight(arriveMs, landMs, met, lands));
                double overRope = overRope(met, lands, outfield.boundaryM());
                eventMs = arriveMs + (int) Math.round((landMs - arriveMs) * overRope);
                // It bounces once among the seats
                legs.add(Leg.flight(landMs, landMs + 400, lands, met.towards(lands, 1.03).atHeight(Vec.BALL_RADIUS)));
                ends = met.towards(lands, overRope).atHeight(0);
                tailMs = 700;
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
                tailMs = 700;
            }
            case Scene.Played _ when through -> {
                // The batter plays, or doesn't, as it passes the crease
                double passes = (Vec.CREASE_Z - from.z()) / (arrives.z() - from.z());
                int legFromMs = bounced ? pitchMs : releaseMs;
                batMs = legFromMs + (int) Math.round((arriveMs - legFromMs) * Math.clamp(passes, 0, 1));
                stroke = appealed || met.x() * off <= 0.25 ? Stroke.MISS : Stroke.LEAVE;
                tailMs = 500;
            }
            case Scene.Played _ -> {
                Vec stops = outfield.spot(shot.angle(), shot.reach()).atHeight(Vec.BALL_RADIUS);
                double metres = met.groundDistanceTo(stops);
                if (shot.aerial()) {
                    eventMs = arriveMs + Math.max(250, ms(Leg.hangTime(metres, 25)));
                    legs.add(Leg.flight(arriveMs, eventMs, met, stops));
                } else {
                    eventMs = arriveMs + Math.max(400, ms(metres / 14));
                    legs.add(Leg.roll(arriveMs, eventMs, met, stops));
                }
                ends = stops.atHeight(0);
                tailMs = 500;
            }
        }
        BallPath path = new BallPath(legs);
        int endMs = Math.max(path.toMs() + 300, eventMs + tailMs);
        return new Flight(path, new Timeline(releaseMs, pitchMs, batMs, eventMs, endMs), stroke, correctionCm, ends);
    }

    private static Window window(Scene scene, Shot shot, Stroke hit) {
        return switch (scene) {
            case Scene.Bowled _ -> new Window(Vec.STUMPS_Z, -0.09, 0.09, 0.1, 0.62, false);
            case Scene.Lbw _ -> new Window(Vec.STUMPS_Z - 0.95, -0.09, 0.09, 0.12, 0.5, false);
            // Exactly where the ball-tracking has it, which was chosen to give the review's verdict
            case Scene.Pad pad -> new Window(pad.impact().z(), pad.offM(), pad.offM(), pad.impact().y(),
                    pad.impact().y(), false);
            // Past the outside edge, or for a catch on the leg side the inside one
            case Scene.Caught caught when caught.edge() -> shot.angle() >= 0
                    ? new Window(Vec.CREASE_Z - 0.1, 0.12, 0.5, 0.35, 1.3, false)
                    : new Window(Vec.CREASE_Z - 0.1, -0.3, -0.05, 0.35, 1.3, false);
            case Scene.Played _ when hit == null -> new Window(Vec.STUMPS_Z, 0, 0, 0.15, 1.8, true);
            // Within the batter's reach, in front of the crease or back in it
            case Scene.Caught _, Scene.Boundary _, Scene.Played _ ->
                    new Window(Vec.CREASE_Z + (Strokes.forward(hit) ? -0.45 : 0.45), -0.5, 0.9, 0.2, 1.5, false);
        };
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
    private static double overRope(Vec from, Vec to, int boundaryM) {
        double dx = to.x() - from.x();
        double dz = to.z() - from.z();
        double a = dx * dx + dz * dz;
        double b = 2 * (from.x() * dx + from.z() * dz);
        double c = from.x() * from.x() + from.z() * from.z() - (double) boundaryM * boundaryM;
        return (-b + Math.sqrt(b * b - 4 * a * c)) / (2 * a);
    }

    static int ms(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 1_000));
    }
}
