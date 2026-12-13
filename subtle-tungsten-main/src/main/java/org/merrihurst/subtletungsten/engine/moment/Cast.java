package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Pace;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Who is in a moment and where each of them is as the bowler sets off. The names are the script's contract with the
 * page.
 */
final class Cast {

    static final String BALL = "ball";
    static final String BOWLER = "bowler";
    static final String STRIKER = "striker";
    static final String NON_STRIKER = "nonStriker";
    static final String KEEPER = "keeper";
    static final String UMPIRE = "umpire";
    static final String SQUARE_LEG_UMPIRE = "squareLegUmpire";

    /** How far behind the bat the keeper stands to the quick bowlers, as a reach, so that an edge's carries to them. */
    private static final int BACK_TO_FAST = 20;
    private static final int BACK_TO_MEDIUM = 14;

    /** In the order the contract lists the actors. */
    private final Map<String, Vec> places = new LinkedHashMap<>();
    private final List<String> fielders;

    private Cast(Field field, Outfield outfield, BowlingAction action, boolean standingUp) {
        int off = outfield.offSign();
        places.put(BOWLER, action.mark());
        // The striker stands on the leg side of the line of the stumps, just inside the crease
        places.put(STRIKER, Vec.onGround(-0.25 * off, Vec.CREASE_Z + 0.2));
        // The non-striker keeps out of the bowler's way, on the other side of the stumps
        places.put(NON_STRIKER, Vec.onGround(-Math.signum(action.bodyX()) * 1.2, -Vec.CREASE_Z - 0.3));
        Vec up = Vec.onGround(0.2 * off, Vec.STUMPS_Z + 0.9);
        places.put(KEEPER, standingUp ? up : switch (action.pace()) {
            case FAST -> back(outfield, BACK_TO_FAST);
            case MEDIUM -> back(outfield, BACK_TO_MEDIUM);
            case SPIN -> up;
        });
        places.put(UMPIRE, Vec.onGround(0, -Vec.STUMPS_Z - 2));
        places.put(SQUARE_LEG_UMPIRE, Vec.onGround(-20.0 * off, Vec.CREASE_Z));
        fielders = field.positions().stream().map(Position::name).toList();
        field.positions().forEach(position -> places.put(position.name(), outfield.place(position)));
    }

    /**
     * @param standingUp whether the keeper is up at the stumps whoever is bowling, as one who stumps the striker must
     *                   have been
     */
    static Cast of(Field field, Outfield outfield, BowlingAction action, boolean standingUp) {
        return new Cast(field, outfield, action, standingUp);
    }

    private static Vec back(Outfield outfield, int reach) {
        Vec behind = outfield.spot(180, reach);
        // A little to the off side, to see round the batter
        return Vec.onGround(0.4 * outfield.offSign(), behind.z());
    }

    /**
     * @return every actor but the ball, in the contract's order
     */
    List<String> actors() {
        return List.copyOf(places.keySet());
    }

    boolean has(String actor) {
        return places.containsKey(actor);
    }

    /**
     * @return where the actor starts
     */
    Vec place(String actor) {
        Vec place = places.get(actor);
        if (place == null) {
            throw new IllegalArgumentException("Nobody is called " + actor);
        }
        return place;
    }

    /**
     * @return the fielders, not the bowler or keeper, from the nearest to that place to the furthest
     */
    List<String> fieldersNearest(Vec there) {
        return fielders.stream().sorted(Comparator.comparingDouble(name -> place(name).groundDistanceTo(there)))
                .toList();
    }
}
