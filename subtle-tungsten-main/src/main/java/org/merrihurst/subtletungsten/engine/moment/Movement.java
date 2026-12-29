package org.merrihurst.subtletungsten.engine.moment;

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

    /** How far out of their ground a stumped striker still is as the bails come off. */
    static final double STRANDED_M = 0.45;

    /** How far to the side of the middle of the pitch the striker runs, off it and on the other side from their partner. */
    private static final double STRIKERS_LANE_M = 1.7;

    /** How far past the crease a batter who is run out carries on. */
    private static final double RUN_THROUGH_M = 2.5;
    /** How much longer the batters take to run through once a run out has been made than they took to run. */
    private static final double EASED_UP = 1.6;

    private static final double JOG_METRES_A_SECOND = 3.5;

    private final Cast cast;
    private final Map<String, List<Keyframe>> moves = new LinkedHashMap<>();

    private Movement(Cast cast) {
        this.cast = cast;
        cast.actors().forEach(actor -> {
            moves.put(actor, new ArrayList<>());
            to(actor, 0, cast.place(actor));
        });
    }

    /**
     * @param party what the moment goes on to celebrate, if anything
     * @return a track for every actor but the ball, in the contract's order
     */
    static List<Track> tracks(Cast cast, BowlingAction action, Scene scene, Flight flight, Shot shot,
                              Optional<Party> party) {
        Movement movement = new Movement(cast);
        Flight.Timeline timeline = flight.timeline();
        movement.to(Cast.BOWLER, timeline.releaseMs(), action.crease());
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
            case Scene.Bowled _, Scene.Lbw _, Scene.Pad _ -> {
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
                movement.to(runOut.fielder(), timeline.batMs() + REACTION_MS, cast.place(runOut.fielder()));
                movement.to(runOut.fielder(), flight.relay().gatherMs(), flight.path().at(flight.relay().gatherMs()));
                // Whoever is at each end gets to the stumps for the throw, whichever end it goes to
                int thereMs = timeline.eventMs() - 300;
                movement.to(Cast.KEEPER, timeline.batMs() + REACTION_MS, cast.place(Cast.KEEPER));
                movement.to(Cast.KEEPER, thereMs, Vec.onGround(0.3, Vec.STUMPS_Z + AT_THE_STUMPS_M));
                movement.to(Cast.BOWLER, thereMs, Vec.onGround(0.3, -Vec.STUMPS_Z - AT_THE_STUMPS_M));
            }
            case Scene.Boundary _ -> cast.fieldersNearest(flight.ends()).stream().limit(2)
                    .forEach(chaser -> movement.run(chaser, timeline.batMs() + REACTION_MS, timeline.eventMs(),
                            flight.ends(), BEATEN_BY_M));
            case Scene.Played _ when shot.nowhere() -> {
                movement.to(Cast.KEEPER, timeline.releaseMs(), cast.place(Cast.KEEPER));
                movement.to(Cast.KEEPER, timeline.eventMs(), flight.ends());
            }
            case Scene.Played _ -> {
                String fielder = shot.fielder() != null && cast.has(shot.fielder().name()) ? shot.fielder().name()
                        : cast.fieldersNearest(flight.ends()).getFirst();
                double metres = cast.place(fielder).groundDistanceTo(flight.ends());
                // They get to it when it stops, or later if it's a long way off, and the script may end first
                int thereMs = Math.max(timeline.eventMs(),
                        timeline.batMs() + (int) Math.round(metres / RUN_METRES_A_SECOND * 1_000));
                movement.run(fielder, timeline.batMs(), Math.min(thereMs, timeline.endMs()), flight.ends(), 0);
            }
        }
        party.ifPresent(movement::party);
        return movement.moves.entrySet().stream().map(move -> new Track(move.getKey(), move.getValue())).toList();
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
                    case LEAVE, MISS -> 0;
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
            to(batter, running.startMs(), last(batter));
            for (int run = 1; run <= running.completed(); run++) {
                to(batter, running.turnMs(run), Vec.onGround(lane, end * Flight.Running.TURN_Z));
                end = -end;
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
        int thereMs = startMs + Math.max(1, (int) Math.round(covered / metresASecond * 1_000));
        to(actor, Math.min(thereMs, toMs), from.towards(towards, covered / metres));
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

    /** Figures stay on the ground, whatever height the place is at. */
    private void to(String actor, int ms, Vec place) {
        moves.get(actor).add(Keyframe.at(ms, place.x(), 0, place.z()));
    }
}
