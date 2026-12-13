package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Keyframe;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Stroke;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Track;
import org.merrihurst.subtletungsten.model.field.Shot;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
     * @return a track for every actor but the ball, in the contract's order
     */
    static List<Track> tracks(Cast cast, BowlingAction action, Scene scene, Flight flight, Shot shot) {
        Movement movement = new Movement(cast);
        Flight.Timeline timeline = flight.timeline();
        movement.to(Cast.BOWLER, timeline.releaseMs(), action.crease());
        movement.batters(timeline, flight.stroke());
        boolean bowlerCatches = scene instanceof Scene.Caught caught && caught.catcher().equals(Cast.BOWLER);
        if (!bowlerCatches) {
            movement.to(Cast.BOWLER, timeline.releaseMs() + BowlingAction.FOLLOW_THROUGH_MS,
                    action.followedThrough());
        }
        switch (scene) {
            case Scene.Bowled _, Scene.Lbw _, Scene.Pad _ -> {
                // Nobody has anywhere to go
            }
            case Scene.Caught caught -> {
                if (!bowlerCatches) {
                    movement.to(caught.catcher(), timeline.batMs(), cast.place(caught.catcher()));
                }
                movement.to(caught.catcher(), timeline.eventMs(), caught.hands());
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
        return movement.moves.entrySet().stream().map(move -> new Track(move.getKey(), move.getValue())).toList();
    }

    private void batters(Flight.Timeline timeline, Stroke stroke) {
        Vec stance = cast.place(Cast.STRIKER);
        to(Cast.STRIKER, timeline.releaseMs(), stance);
        double step = switch (stroke) {
            case FORWARD, DRIVE, SWEEP, LOFT -> -0.5;
            case BACK, CUT, PULL -> 0.3;
            case LEAVE, MISS -> 0;
        };
        if (step != 0) {
            to(Cast.STRIKER, timeline.batMs(), Vec.onGround(stance.x(), stance.z() + step));
        }
        // The non-striker backs up as the ball is bowled
        Vec ground = cast.place(Cast.NON_STRIKER);
        to(Cast.NON_STRIKER, timeline.releaseMs(), ground);
        to(Cast.NON_STRIKER, timeline.batMs(), Vec.onGround(ground.x(), ground.z() + 1.5));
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
