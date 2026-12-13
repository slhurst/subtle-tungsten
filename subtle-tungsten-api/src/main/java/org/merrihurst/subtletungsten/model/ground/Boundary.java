package org.merrihurst.subtletungsten.model.ground;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Where the rope is: its distance from the middle of the pitch on each of {@link #BEARINGS} bearings, equally spaced and
 * clockwise from straight beyond end {@code A}, as the 3D stage measures them ({@code docs/3d-moments.md}). Between two
 * of them the distance is interpolated. Every ground is round for now, but the radii are kept so that a ground that
 * isn't ({@code docs/grounds.md}) needs no new record or save format.
 *
 * @param radiiM the distance on each bearing in metres, the first straight beyond end {@code A}
 */
public record Boundary(List<Double> radiiM) {

    /** How many bearings the rope's distance is given on. */
    public static final int BEARINGS = 16;

    /**
     * The boundary every match was played with before grounds differed, and the one other grounds are judged against:
     * about the middle of the grounds' sizes in the static data.
     */
    public static final int REFERENCE_M = 68;

    /** A round ground of {@link #REFERENCE_M}. */
    public static final Boundary REFERENCE = round(REFERENCE_M);

    public Boundary {
        radiiM = List.copyOf(Objects.requireNonNull(radiiM, "radiiM"));
        if (radiiM.size() != BEARINGS) {
            throw new IllegalArgumentException("A boundary has " + BEARINGS + " radii, not " + radiiM.size());
        }
        for (double radius : radiiM) {
            if (!(radius > 0) || Double.isInfinite(radius)) {
                throw new IllegalArgumentException("A boundary's radius must be a positive distance, not " + radius);
            }
        }
    }

    /**
     * @return a rope that is the same distance away all round
     */
    public static Boundary round(double metres) {
        return new Boundary(Collections.nCopies(BEARINGS, metres));
    }

    /**
     * @param bearingDeg degrees clockwise from straight beyond end {@code A}; any value, as it's taken round the circle
     * @return how far the rope is in that direction, in metres
     */
    public double distanceTowards(double bearingDeg) {
        double step = 360.0 / BEARINGS;
        double at = ((bearingDeg % 360) + 360) % 360 / step;
        int below = (int) Math.floor(at) % BEARINGS;
        int above = (below + 1) % BEARINGS;
        double along = at - Math.floor(at);
        return radiiM.get(below) * (1 - along) + radiiM.get(above) * along;
    }

    /**
     * @return the rope's average distance, in metres, which is its only one on a round ground
     */
    public double meanM() {
        return radiiM.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }
}
