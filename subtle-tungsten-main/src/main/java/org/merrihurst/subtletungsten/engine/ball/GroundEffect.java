package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;

import java.util.Objects;

/**
 * The ground a ball is played at, so far as it changes the odds: where its rope is. This is what a {@link Delivery} and
 * {@code OverCalculator.Conditions} carry, and {@link GroundOdds} says what it does. {@link #NEUTRAL}, the reference
 * ground's round rope, changes nothing, so a match played there draws and scores as every match did before grounds
 * counted.
 */
public record GroundEffect(Boundary boundary) {

    /** A round rope {@link Boundary#REFERENCE_M} away, as every match had before grounds differed. */
    public static final GroundEffect NEUTRAL = new GroundEffect(Boundary.REFERENCE);

    public GroundEffect {
        Objects.requireNonNull(boundary, "boundary");
    }

    public static GroundEffect of(MatchGround ground) {
        return new GroundEffect(ground.boundary());
    }

    /**
     * @return how far away the rope is, on average, in metres. Every ground is round for now, so it's the same in
     * whichever direction a shot is hit
     */
    double distanceM() {
        return boundary.meanM();
    }

    /**
     * @return how many times as many catches as on the reference ground the fielders in the deep take here (see
     * {@link GroundOdds#deepCatchFactor()}), for whoever shares the catches out among the fielders
     */
    public double deepCatchFactor() {
        return GroundOdds.at(distanceM()).deepCatchFactor();
    }
}
