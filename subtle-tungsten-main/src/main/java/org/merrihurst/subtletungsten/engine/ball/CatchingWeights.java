package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Zone;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Who takes a catch, with a field set: the keeper some of the time, the bowler now and then, and otherwise a position,
 * by how often shots go there and how close it is. {@code Fielding} draws the catcher by these weights, and the odds
 * use the same ones to know how many catches are taken in the deep, so that a ground that changes those (see
 * {@link GroundOdds}) changes the same catches in both.
 */
public final class CatchingWeights {

    /**
     * Who takes a catch when the side has a keeper: they stand behind the edge, so take about a quarter of them.
     */
    public static final int KEEPER_CATCHES_ONE_IN = 4;

    /**
     * With a field set, how often a catch the keeper doesn't take is the bowler's own.
     */
    public static final int CAUGHT_AND_BOWLED_ONE_IN = 20;

    /** The reference ground, where the fielders in the deep take the catches they always did. */
    public static final ToDoubleFunction<Zone> NO_GROUND = _ -> 1;

    private CatchingWeights() {
    }

    /**
     * How likely each position is to take a catch that neither the keeper nor the bowler does. A position is
     * weighted by its zone's share of the shots, and a close catcher four times as much, as edges and bat-pad chances
     * go to them. When the shot was aimed at a zone with a fielder in the ring or the deep, those fielders take the
     * catches that aren't the close catchers': each is weighted by every shot rather than by their zone's share, so
     * that over the zones a shot is aimed at, each takes about the share of the catches they did without a direction.
     * That's per fielder, so a zone with two of them takes twice the catches from the close catchers that a zone with
     * one does, as two fielders there would.
     *
     * @param shots       how often shots go to each zone, as {@link ShotZones#shots} gives them
     * @param towards     the zone the shot was aimed at, or {@code null} if it wasn't modelled
     * @param deepCatches multiplies the weight of a fielder in the deep in each zone, as a ground's boundary does
     *                    (see {@link GroundEffect#deepCatchFactor}); at exactly 1 the weights are as they were before
     *                    grounds counted
     * @return a weight for each of the {@code positions}, in their order
     */
    public static double[] of(List<Position> positions, int[] shots, Zone towards,
                                ToDoubleFunction<Zone> deepCatches) {
        // Not streams, here or below, as a ground or a wind that changes the catches in the deep asks on every ball
        boolean aimed = aimedAtAFielder(positions, towards);
        double total = total(shots);
        double[] weights = new double[positions.size()];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = weight(positions.get(i), shots, towards, aimed, total);
        }
        for (int i = 0; i < weights.length; i++) {
            if (positions.get(i).depth() == Depth.DEEP) {
                double factor = deepCatches.applyAsDouble(positions.get(i).zone());
                if (factor != 1) {
                    weights[i] *= factor;
                }
            }
        }
        return weights;
    }

    /**
     * @return the share of a side's catches, the keeper's and the bowler's among them, that fielders in the deep
     * take with this field, on the reference ground
     */
    static double inTheDeep(Field field, int[] shots, Zone towards) {
        List<Position> positions = field.positions();
        boolean aimed = aimedAtAFielder(positions, towards);
        double total = total(shots);
        // Each weight is a whole number, so adding them up in any order comes to the same
        double all = 0;
        double deep = 0;
        for (int i = 0; i < positions.size(); i++) {
            Position at = positions.get(i);
            double weight = weight(at, shots, towards, aimed, total);
            all += weight;
            if (at.depth() == Depth.DEEP) {
                deep += weight;
            }
        }
        if (deep == 0) {
            return 0;
        }
        return (1 - 1.0 / KEEPER_CATCHES_ONE_IN) * (1 - 1.0 / CAUGHT_AND_BOWLED_ONE_IN) * deep / all;
    }

    /**
     * @return whether the shot was aimed at a zone with a fielder in the ring or the deep, who then take the catches
     * that aren't the close catchers'
     */
    private static boolean aimedAtAFielder(List<Position> positions, Zone towards) {
        if (towards == null) {
            return false;
        }
        for (int i = 0; i < positions.size(); i++) {
            Position at = positions.get(i);
            if (at.depth() != Depth.CLOSE && at.zone() == towards) {
                return true;
            }
        }
        return false;
    }

    private static double total(int[] shots) {
        int total = 0;
        for (int shot : shots) {
            total += shot;
        }
        return total;
    }

    /**
     * @return a position's weight on the reference ground, as {@link #of} describes it
     */
    private static double weight(Position at, int[] shots, Zone towards, boolean aimed, double total) {
        if (!aimed || at.depth() == Depth.CLOSE) {
            return shots[at.zone().ordinal()] * (at.depth() == Depth.CLOSE ? 4 : 1);
        }
        return at.zone() == towards ? total : 0;
    }
}
