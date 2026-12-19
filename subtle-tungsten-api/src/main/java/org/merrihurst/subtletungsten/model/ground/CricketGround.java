package org.merrihurst.subtletungsten.model.ground;

import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.Objects;

/**
 * How a club's ground plays cricket, which the career keeps on its {@link Ground} without reading it.
 *
 * @param pitchLeaning the sort of pitch the ground tends to produce
 * @param boundary     where the rope is
 */
public record CricketGround(PitchType pitchLeaning, Boundary boundary) implements Ground.Playing {

    /** A ground that plays as the engine was calibrated on, for one that keeps no cricket of its own. */
    public static final CricketGround REFERENCE = new CricketGround(PitchType.BALANCED, Boundary.REFERENCE);

    public CricketGround {
        Objects.requireNonNull(pitchLeaning, "pitchLeaning");
        Objects.requireNonNull(boundary, "boundary");
    }

    /**
     * A ground whose rope is the same distance away all round.
     */
    public CricketGround(PitchType pitchLeaning, int boundaryMetres) {
        this(pitchLeaning, Boundary.round(boundaryMetres));
    }

    /**
     * @return how the ground plays cricket, or the reference ground's way for one that keeps none
     */
    public static CricketGround of(Ground ground) {
        return ground.playing() instanceof CricketGround cricket ? cricket : REFERENCE;
    }

    /**
     * @return how far the rope is on average, to the nearest metre, for whatever has room for only one distance, such
     * as a page's summary or a 3D page too old to draw the rope's shape
     */
    public int boundaryMetres() {
        return (int) Math.round(boundary.meanM());
    }
}
