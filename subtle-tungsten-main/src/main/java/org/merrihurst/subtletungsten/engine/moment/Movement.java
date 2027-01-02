package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Cue;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Stroke;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Track;
import org.merrihurst.subtletungsten.model.field.Shot;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where the figures go during a moment. Everyone stands where the field and the laws put them; the bowler runs in and
 * follows through; and whoever the ball is going to goes to meet it. A figure has a keyframe only where it changes
 * what it's doing, as the page moves it in straight lines between them.
 */
final class Movement {

    /** A fielder's running speed over more than a few strides. */
    private static final double RUN_METRES_A_SECOND = 6.5;

    /** How long a fielder takes to see where the ball is going. */
    private static final int REACTION_MS = 250;

    /** How far short of a boundary the fielders chasing it are when it gets there, or they'd have stopped it. */
    private static final double BEATEN_BY_M = 3;

    /** How far behind the stumps whoever breaks the wicket stands. */
    private static final double AT_THE_STUMPS_M = 0.55;

    /** Where the keeper stands when they have come up to the stumps for a throw. */
    static final Vec KEEPER_AT_THE_STUMPS = Vec.onGround(0.3, Vec.STUMPS_Z + AT_THE_STUMPS_M);

    /** How far from a ball a fielder stops to pick it up, which nobody does from on top of it. */
    static final double PICKS_UP_FROM_M = 0.4;

    /** How far out of their ground a stumped striker still is as the bails come off. */
    static final double STRANDED_M = 0.45;

    /** How far to the side of the middle of the pitch the striker runs, off it and on the other side from their partner. */
    private static final double STRIKERS_LANE_M = 1.7;

    /** How far past the crease a batter who is run out carries on. */
    private static final double RUN_THROUGH_M = 2.5;
    /** How much longer the batters take to run through once a run out has been made than they took to run. */
    private static final double EASED_UP = 1.6;

    private static final double JOG_METRES_A_SECOND = 3.5;

    /**
     * How fast those near a batter who has been hurt come over, how far from the batter they stop, and how far apart
     * round the batter, as an angle, two of them stand.
     */
    private static final double HURRYING_METRES_A_SECOND = 5.2;
    private static final double ROUND_THE_HURT_M = 1.6;
    private static final double APART_RADIANS = 0.6;
    /** How much further from the batter somebody stands who has to stand behind another. */
    private static final double BEHIND_M = 0.9;

    /**
     * Where the camera that films a batter who has been hurt is from them (the contract's {@code STRIKER}): so far to
     * the off side, and so far along the pitch towards its middle.
     */
    private static final double CAMERA_TO_OFF_M = 7.5;
    private static final double CAMERA_ALONG_M = 4.5;

    /** How fast a batter who is out walks off, and how long after they're told they stand there first. */
    private static final double WALK_METRES_A_SECOND = 1.4;
    private static final int LINGERS_MS = 1_100;
    /** The shortest walk worth starting before the script ends. */
    private static final int SHORTEST_WALK_MS = 300;
    /** How far a batter walking off goes away from the middle of the pitch for each metre they go to the side. */
    private static final double WALK_SLANT = 0.35;

    /** How close a fielder running to celebrate may pass to a batter, and how wide of one they go if it's closer. */
    private static final double BRUSHING_M = 1.1;
    private static final double WIDE_OF_BATTER_M = 1.4;
    /** How often a run is looked at for a batter in its way. */
    private static final int STEP_MS = 50;

    private final Cast cast;
    private final Map<String, List<Keyframe>> moves = new LinkedHashMap<>();

    private Movement(Cast cast) {
        this.cast = cast;
        cast.actors().forEach(actor -> {
            moves.put(actor, new ArrayList<>());
            to(actor, 0, cast.walkingIn().getOrDefault(actor, cast.place(actor)));
        });
    }

    /**
     * Where everyone goes.
     *
     * @param tracks  a track for every actor but the ball, in the contract's order
     * @param walkOff the cue of a batter who is out setting off for the pavilion, if one does before the script ends
     */
    record Moves(List<Track> tracks, Optional<Cue> walkOff) {
    }

    /**
     * @param party  what the moment goes on to celebrate, if anything
     * @param toldMs when a batter is told they're out, or -1 if nobody is or the decision is reviewed
     * @param hurt   the blow that hurt the batter, if the ball did
     */
    static Moves of(Cast cast, BowlingAction action, Scene scene, Flight flight, Shot shot, Optional<Party> party,
                    int toldMs, Optional<Hurt> hurt) {
        Movement movement = new Movement(cast);
        Flight.Timeline timeline = flight.timeline();
        movement.to(Cast.BOWLER, timeline.releaseMs(), action.crease());
        movement.walkIn(timeline.releaseMs());
        movement.batters(timeline, flight.stroke(), scene);
        if (flight.running() != null) {
            movement.running(flight.running(), timeline.eventMs());
        }
        boolean bowlerCatches = (scene instanceof Scene.Caught caught && caught.catcher().equals(Cast.BOWLER))
                || (scene instanceof Scene.Dropped dropped && dropped.catcher().equals(Cast.BOWLER));
        if (!bowlerCatches) {
            movement.to(Cast.BOWLER, timeline.releaseMs() + BowlingAction.FOLLOW_THROUGH_MS,
                    action.followedThrough());
        }
        switch (scene) {
            case Scene.Bowled _, Scene.Lbw _, Scene.Pad _, Scene.Struck _ -> {
                // Nobody has anywhere to go
            }
            case Scene.Caught caught -> movement.catcher(caught.catcher(), caught.hands(), timeline, bowlerCatches);
            case Scene.Dropped dropped ->
                    movement.catcher(dropped.catcher(), dropped.hands(), timeline, bowlerCatches);
            case Scene.Stumped stumped -> {
                int arriveMs = stumped.taken() ? timeline.eventMs() - Flight.BREAK_MS : timeline.eventMs();
                Vec gloves = flight.path().at(arriveMs);
                movement.to(Cast.KEEPER, timeline.releaseMs(), cast.place(Cast.KEEPER));
                movement.to(Cast.KEEPER, arriveMs, Vec.onGround(gloves.x() * 0.7, Vec.STUMPS_Z + 0.8));
                if (stumped.taken()) {
                    // In to the stumps with it
                    movement.to(Cast.KEEPER, timeline.eventMs(),
                            Vec.onGround(gloves.x() * 0.5, Vec.STUMPS_Z + AT_THE_STUMPS_M));
                }
            }
            case Scene.HitWicket _ -> {
                movement.to(Cast.KEEPER, timeline.releaseMs(), cast.place(Cast.KEEPER));
                movement.to(Cast.KEEPER, flight.path().toMs(), flight.ends());
            }
            case Scene.RunOut runOut -> {
                movement.gather(runOut.fielder(), timeline.batMs() + REACTION_MS, flight.relay().gatherMs(),
                        flight.path().at(flight.relay().gatherMs()));
                // Whoever is at each end gets to the stumps for the throw, whichever end it goes to
                int thereMs = timeline.eventMs() - 300;
                movement.comeUp(Cast.KEEPER, timeline.batMs() + REACTION_MS, thereMs, KEEPER_AT_THE_STUMPS);
                movement.comeUp(Cast.BOWLER, timeline.batMs() + REACTION_MS, thereMs,
                        Vec.onGround(0.3, -Vec.STUMPS_Z - AT_THE_STUMPS_M));
            }
            case Scene.Boundary _ -> cast.fieldersNearest(flight.ends()).stream().limit(2)
                    .forEach(chaser -> movement.run(chaser, timeline.batMs() + REACTION_MS, timeline.eventMs(),
                            flight.ends(), BEATEN_BY_M));
            case Scene.Played _ when shot.nowhere() -> {
                movement.to(Cast.KEEPER, timeline.releaseMs(), cast.place(Cast.KEEPER));
                movement.to(Cast.KEEPER, timeline.eventMs(), flight.ends());
            }
            case Scene.Played played when flight.relay() == null -> {
                String fielder = played.fielder();
                double metres = cast.place(fielder).groundDistanceTo(flight.ends());
                // It's a long way off, and the script ends before they get to it
                int thereMs = Math.max(timeline.eventMs(),
                        timeline.batMs() + (int) Math.round(metres / RUN_METRES_A_SECOND * 1_000));
                movement.run(fielder, timeline.batMs(), Math.min(thereMs, timeline.endMs()), flight.ends(), 0);
            }
            case Scene.Played played -> {
                movement.gather(played.fielder(), timeline.batMs() + REACTION_MS, flight.relay().gatherMs(),
                        flight.ends());
                if (flight.relay().thrown()) {
                    // The keeper comes up to the stumps for the throw
                    movement.comeUp(Cast.KEEPER, timeline.batMs() + REACTION_MS, flight.path().toMs() - 300,
                            KEEPER_AT_THE_STUMPS);
                }
            }
        }
        Optional<Cue> walkOff = toldMs < 0 ? Optional.empty()
                : movement.walkOff(scene, toldMs + LINGERS_MS, party.map(Party::endMs).orElse(timeline.endMs()));
        party.ifPresent(movement::party);
        hurt.ifPresent(movement::tend);
        List<Track> tracks = movement.moves.entrySet().stream().map(move -> new Track(move.getKey(), move.getValue())).toList();
        return new Moves(tracks, walkOff);
    }

    /**
     * The fielders who aren't close to the bat walk in with the bowler, and are still, where the field has them, as the
     * ball is let go.
     */
    private void walkIn(int releaseMs) {
        cast.walkingIn().forEach((fielder, from) -> {
            if (releaseMs > Cast.WALK_IN_MS) {
                to(fielder, releaseMs - Cast.WALK_IN_MS, from);
            }
            to(fielder, releaseMs, cast.place(fielder));
        });
    }

    private void catcher(String catcher, Vec hands, Flight.Timeline timeline, boolean bowlerCatches) {
        if (!bowlerCatches) {
            to(catcher, timeline.batMs(), cast.place(catcher));
        }
        to(catcher, timeline.eventMs(), hands);
    }

    private void batters(Flight.Timeline timeline, Stroke stroke, Scene scene) {
        Vec stance = cast.place(Cast.STRIKER);
        to(Cast.STRIKER, timeline.releaseMs(), stance);
        switch (scene) {
            case Scene.Stumped stumped -> {
                // Down the pitch to meet it, and back too late, or for a stumping missed just in time
                to(Cast.STRIKER, timeline.batMs(),
                        Vec.onGround(stance.x(), Vec.CREASE_Z - Flight.DOWN_THE_PITCH_M + 0.2));
                if (stumped.taken()) {
                    to(Cast.STRIKER, timeline.eventMs(), Vec.onGround(stance.x(), Vec.CREASE_Z - STRANDED_M));
                    to(Cast.STRIKER, timeline.eventMs() + 500, Vec.onGround(stance.x(), Vec.CREASE_Z + 0.1));
                } else {
                    to(Cast.STRIKER, timeline.eventMs() + 450, Vec.onGround(stance.x(), Vec.CREASE_Z + 0.2));
                }
            }
            // Right back on to the stumps
            case Scene.HitWicket _ -> to(Cast.STRIKER, timeline.batMs(), Vec.onGround(stance.x(), Vec.STUMPS_Z - 0.3));
            default -> {
                double step = switch (stroke) {
                    case FORWARD, DRIVE, SWEEP, LOFT, RAMP, REVERSE_SWEEP, SWITCH_HIT -> -0.5;
                    case BACK, CUT, PULL -> 0.3;
                    case LEAVE, MISS, PADDED, FLINCH -> 0;
                };
                if (step != 0) {
                    to(Cast.STRIKER, timeline.batMs(), Vec.onGround(stance.x(), stance.z() + step));
                }
            }
        }
        // The non-striker backs up as the ball is bowled
        Vec ground = cast.place(Cast.NON_STRIKER);
        to(Cast.NON_STRIKER, timeline.releaseMs(), ground);
        to(Cast.NON_STRIKER, timeline.batMs(), Vec.onGround(ground.x(), ground.z() + 1.5));
    }

    /**
     * The batters run, each up and down a side of the pitch of their own, turning together. On a run that a run out
     * cuts short, both are as far short of their creases when the wicket is broken, and run on through.
     * {@link Flight.Running} has the times, so that the running takes as long as the fielding was fitted to.
     *
     * @param brokenMs when the wicket is broken, for a run that's cut short
     */
    private void running(Flight.Running running, int brokenMs) {
        double partnersSide = Math.signum(cast.place(Cast.NON_STRIKER).x());
        for (String batter : List.of(Cast.STRIKER, Cast.NON_STRIKER)) {
            boolean striker = batter.equals(Cast.STRIKER);
            double lane = striker ? -partnersSide * STRIKERS_LANE_M : cast.place(Cast.NON_STRIKER).x();
            // Which end they're running to, as the script's z axis has them: the striker first to the bowler's
            int end = striker ? -1 : 1;
            Vec from = last(batter);
            to(batter, running.startMs(), from);
            for (int run = 1; run <= running.completed(); run++) {
                Vec turn = Vec.onGround(lane, end * Flight.Running.TURN_Z);
                // Pulling up as they ground the bat
                to(batter, running.turnMs(run) - running.pullingUpMs(),
                        turn.towards(from, Flight.Running.PULLS_UP_M / turn.groundDistanceTo(from)));
                to(batter, running.turnMs(run), turn);
                end = -end;
                if (run < running.completed() || running.cutShort()) {
                    // They turn, and are in their stride again a little way down the pitch
                    to(batter, running.leavesMs(run), turn);
                    from = Vec.onGround(lane, end * (Flight.Running.PULLS_UP_M - Flight.Running.TURN_Z));
                    to(batter, running.leavesMs(run) + running.pullingUpMs(), from);
                }
            }
            if (running.cutShort()) {
                to(batter, brokenMs, Vec.onGround(lane, end * (Vec.CREASE_Z - running.shortM())));
                double onM = running.shortM() + RUN_THROUGH_M;
                // They ease up once the wicket is broken, as one of them is out
                to(batter, brokenMs + (int) Math.round(running.runMs() * onM / Flight.Running.RUN_M * EASED_UP),
                        Vec.onGround(lane, end * (Vec.CREASE_Z + RUN_THROUGH_M)));
            }
        }
    }

    /**
     * The batter who is out walks off, to the side of the pitch they're already on and away from its middle, where
     * the fielders run to celebrate. A script is often over before they've gone far, or have set off at all.
     *
     * @return the cue of them setting off, if they do
     */
    private Optional<Cue> walkOff(Scene scene, int fromMs, int toMs) {
        String out = scene instanceof Scene.RunOut runOut && runOut.nonStrikerOut() ? Cast.NON_STRIKER : Cast.STRIKER;
        // The step to the ball is a stride the page makes with the legs, so a batter who took no more than that
        // sets off from where they stood
        boolean stood = !(scene instanceof Scene.RunOut || scene instanceof Scene.Stumped
                || scene instanceof Scene.HitWicket);
        Vec from = stood ? cast.place(out) : last(out);
        int startMs = Math.max(fromMs, moves.get(out).getLast().t() + 1);
        if (toMs - startMs < SHORTEST_WALK_MS) {
            return Optional.empty();
        }
        double metres = WALK_METRES_A_SECOND * (toMs - startMs) / 1_000;
        double sideways = metres / Math.hypot(1, WALK_SLANT);
        to(out, startMs, from);
        to(out, toMs, Vec.onGround(from.x() + (from.x() < 0 ? -1 : 1) * sideways,
                from.z() + (from.z() < 0 ? -1 : 1) * sideways * WALK_SLANT));
        return Optional.of(new Cue(startMs, CueKind.WALK_OFF, out, null));
    }

    /**
     * What there is to celebrate. The fielding side runs to the bowler, as far as the time left lets each of them
     * get. A batter who has reached a milestone stays to salute while their partner comes over, and batters who have
     * won the match run to each other.
     */
    private void party(Party party) {
        int fromMs = party.atMs() + REACTION_MS;
        if (!party.batting()) {
            Vec bowler = last(Cast.BOWLER);
            int i = 0;
            for (String actor : cast.actors()) {
                boolean fielding = !List.of(Cast.BOWLER, Cast.STRIKER, Cast.NON_STRIKER, Cast.UMPIRE,
                        Cast.SQUARE_LEG_UMPIRE).contains(actor);
                if (fielding) {
                    // They stop in a ring round the bowler, not on top of each other
                    gather(actor, fromMs, party.endMs(), bowler, 1.2 + 0.4 * (i++ % 3), RUN_METRES_A_SECOND);
                }
            }
        } else if (party.win()) {
            Vec striker = last(Cast.STRIKER);
            Vec partner = last(Cast.NON_STRIKER);
            Vec between = striker.towards(partner, 0.5);
            gather(Cast.STRIKER, fromMs, party.endMs(), between, 0.5, JOG_METRES_A_SECOND * 1.5);
            gather(Cast.NON_STRIKER, fromMs, party.endMs(), between, 0.5, JOG_METRES_A_SECOND * 1.5);
        } else {
            // At a run, as they may be the length of the pitch away and have to be in the picture before it ends
            gather(Cast.NON_STRIKER, fromMs, party.endMs(), last(Cast.STRIKER), 1.5, RUN_METRES_A_SECOND);
        }
    }

    /**
     * Whoever is near comes over to a batter who has been hurt, wherever the batter has got to: their partner, the
     * keeper, the bowler and the two nearest fielders, as far as the time left lets each of them get. Each makes for
     * the side of the batter they come from, and one who comes the same way as another stands beside them. Nobody
     * stands between the batter and the camera that is on them by then, and no fielder comes from where it is, who
     * would run across the picture.
     */
    private void tend(Hurt hurt) {
        Vec batter = last(Cast.STRIKER);
        double filmedFrom = Math.atan2(hurt.off() * CAMERA_TO_OFF_M, batter.z() < 0 ? CAMERA_ALONG_M : -CAMERA_ALONG_M);
        List<String> near = new ArrayList<>(List.of(Cast.NON_STRIKER, Cast.KEEPER, Cast.BOWLER));
        near.addAll(cast.fieldersNearest(batter).stream()
                .filter(fielder -> between(bearing(batter, last(fielder)), filmedFrom) >= APART_RADIANS)
                .limit(2).toList());
        List<Double> taken = new ArrayList<>(List.of(filmedFrom));
        for (String actor : near) {
            double from = bearing(batter, last(actor));
            double bearing = placeRound(from, filmedFrom, taken);
            // With no place left on their side, they stand behind whoever came that way before them
            double away = Double.isNaN(bearing) ? ROUND_THE_HURT_M + BEHIND_M : ROUND_THE_HURT_M;
            if (Double.isNaN(bearing)) {
                bearing = from;
            } else {
                taken.add(bearing);
            }
            Vec beside = Vec.onGround(batter.x() + Math.sin(bearing) * away, batter.z() + Math.cos(bearing) * away);
            gather(actor, hurt.downMs() + REACTION_MS, hurt.endMs(), beside, 0, HURRYING_METRES_A_SECOND);
        }
    }

    /**
     * @param from       the side of the batter somebody comes from
     * @param filmedFrom the side the camera is on
     * @return the nearest free place round the batter to the side they come from, one way round and then the other,
     * which is on the same side of the camera as they are, so that getting there never takes them across the picture;
     * or {@code NaN} if there is none
     */
    private static double placeRound(double from, double filmedFrom, List<Double> taken) {
        boolean clockwise = Math.IEEEremainder(from - filmedFrom, 2 * Math.PI) > 0;
        for (int round = 0; round <= 5; round++) {
            for (int way = 1; way >= -1; way -= 2) {
                double bearing = from + way * round * APART_RADIANS;
                if (!crowded(bearing, taken)
                        && Math.IEEEremainder(bearing - filmedFrom, 2 * Math.PI) > 0 == clockwise) {
                    return bearing;
                }
            }
        }
        return Double.NaN;
    }

    private static boolean crowded(double bearing, List<Double> taken) {
        return taken.stream().anyMatch(other -> between(bearing, other) < APART_RADIANS * 0.99);
    }

    /**
     * @return which way a place is from another, as an angle from straight down the pitch
     */
    private static double bearing(Vec from, Vec to) {
        return Math.atan2(to.x() - from.x(), to.z() - from.z());
    }

    /**
     * @return the angle between two bearings, the short way round
     */
    private static double between(double bearing, double other) {
        return Math.abs(Math.IEEEremainder(bearing - other, 2 * Math.PI));
    }

    /**
     * Sends an actor from wherever they've got to towards a place, to stop short of it, as far as they can get by the
     * time given.
     */
    private void gather(String actor, int fromMs, int toMs, Vec towards, double shortBy, double metresASecond) {
        List<Keyframe> made = moves.get(actor);
        Vec from = last(actor);
        int startMs = Math.max(fromMs, made.getLast().t() + 1);
        double metres = from.groundDistanceTo(towards);
        double covered = Math.min(metresASecond * (toMs - startMs) / 1_000, metres - shortBy);
        if (covered <= 0) {
            return;
        }
        to(actor, startMs, from);
        Vec there = from.towards(towards, covered / metres);
        int thereMs = Math.min(toMs, startMs + Math.max(1, (int) Math.round(covered / metresASecond * 1_000)));
        if (!isBatter(actor)) {
            there = clearOfTheBatters(there, thereMs);
            roundTheBatters(actor, from, there, startMs, thereMs);
        }
        to(actor, thereMs, there);
    }

    private static boolean isBatter(String actor) {
        return actor.equals(Cast.STRIKER) || actor.equals(Cast.NON_STRIKER);
    }

    /**
     * @return a fielder's place at the end of a run, moved straight back from a batter it's on top of
     */
    private Vec clearOfTheBatters(Vec there, int ms) {
        for (String batter : List.of(Cast.STRIKER, Cast.NON_STRIKER)) {
            Vec standing = at(batter, ms);
            double apart = standing.groundDistanceTo(there);
            if (apart > 0 && apart < WIDE_OF_BATTER_M) {
                return standing.towards(there, WIDE_OF_BATTER_M / apart);
            }
        }
        return there;
    }

    /**
     * Turns a fielder's run aside from a batter it would go through, on whichever side of the batter it already
     * passes. Only the nearest batter is gone round, as the two are a pitch apart. Going round is so little further that they still get there at the same time.
     */
    private void roundTheBatters(String actor, Vec from, Vec there, int startMs, int thereMs) {
        double metres = from.groundDistanceTo(there);
        double nearest = BRUSHING_M;
        int asideMs = -1;
        Vec aside = null;
        for (String batter : List.of(Cast.STRIKER, Cast.NON_STRIKER)) {
            for (int ms = startMs + STEP_MS; ms < thereMs - STEP_MS; ms += STEP_MS) {
                Vec passing = from.towards(there, (double) (ms - startMs) / (thereMs - startMs));
                Vec standing = at(batter, ms);
                double apart = passing.groundDistanceTo(standing);
                if (apart < nearest) {
                    nearest = apart;
                    asideMs = ms;
                    // Square to the run, to the side of the batter the runner is on
                    double acrossX = (there.z() - from.z()) / metres;
                    double acrossZ = -(there.x() - from.x()) / metres;
                    double side = (passing.x() - standing.x()) * acrossX + (passing.z() - standing.z()) * acrossZ < 0
                            ? -1 : 1;
                    aside = Vec.onGround(standing.x() + side * acrossX * WIDE_OF_BATTER_M,
                            standing.z() + side * acrossZ * WIDE_OF_BATTER_M);
                }
            }
        }
        if (aside != null) {
            to(actor, asideMs, aside);
        }
    }

    /**
     * @return where an actor is at a time, by their moves so far
     */
    private Vec at(String actor, int ms) {
        List<Keyframe> made = moves.get(actor);
        for (int i = 1; i < made.size(); i++) {
            Keyframe before = made.get(i - 1);
            Keyframe after = made.get(i);
            if (ms < after.t()) {
                double gone = Math.max(0, (double) (ms - before.t()) / (after.t() - before.t()));
                return Vec.onGround(before.x(), before.z()).towards(Vec.onGround(after.x(), after.z()), gone);
            }
        }
        return last(actor);
    }

    /**
     * @return where an actor's moves so far leave them
     */
    private Vec last(String actor) {
        Keyframe last = moves.get(actor).getLast();
        return Vec.onGround(last.x(), last.z());
    }

    /**
     * Sends a fielder from where they stand towards a place, no faster than they can run.
     *
     * @param shortBy how far short of it they must still be at the end
     */
    private void run(String actor, int fromMs, int toMs, Vec towards, double shortBy) {
        Vec from = cast.place(actor);
        double metres = from.groundDistanceTo(towards);
        double covered = Math.min(RUN_METRES_A_SECOND * (toMs - fromMs) / 1_000, metres - shortBy);
        if (covered <= 0) {
            return;
        }
        to(actor, fromMs, from);
        to(actor, toMs, from.towards(towards, covered / metres));
    }

    /**
     * Sends a fielder to a ball they pick up: off once they have seen where it's going, or later for one they needn't
     * hurry to, as nobody dawdles to a ball, and at it as they gather it, a stride short so that it's in front of them.
     */
    private void gather(String fielder, int seesMs, int gatherMs, Vec ball) {
        Vec from = cast.place(fielder);
        double metres = from.groundDistanceTo(ball);
        Vec there = metres > PICKS_UP_FROM_M ? from.towards(ball, 1 - PICKS_UP_FROM_M / metres) : from;
        to(fielder, Math.max(seesMs, gatherMs - joggingMs(from, there)), from);
        to(fielder, gatherMs, there);
    }

    /**
     * Sends whoever is to take a throw up to the stumps for it, at a jog at the least, to wait for it there.
     *
     * @param byMs when they have to be there
     */
    private void comeUp(String actor, int seesMs, int byMs, Vec stumps) {
        Vec from = last(actor);
        int fromMs = Math.max(seesMs, moves.get(actor).getLast().t() + 1);
        to(actor, fromMs, from);
        to(actor, Math.max(fromMs + 1, Math.min(byMs, fromMs + joggingMs(from, stumps))), stumps);
    }

    /**
     * @return how long it takes to jog from one place to another
     */
    private static int joggingMs(Vec from, Vec there) {
        return Flight.ms(from.groundDistanceTo(there) / JOG_METRES_A_SECOND);
    }

    /** Figures stay on the ground, whatever height the place is at. */
    private void to(String actor, int ms, Vec place) {
        moves.get(actor).add(Keyframe.at(ms, place.x(), 0, place.z()));
    }
}
