package org.merrihurst.subtletungsten.model.ground;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Where the rope is: its distance from the middle of the pitch on each of {@link #BEARINGS} bearings, equally spaced and
 * clockwise from straight beyond end {@code A}, as the 3D stage measures them ({@code docs/3d-moments.md}). Between two
 * of them the distance is interpolated.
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

    /**
     * The women's game's reference, which {@link #REFERENCE} becomes with the rope brought in (see {@link #forWomen}),
     * and the distance a women's match's boundaries are judged against.
     */
    public static final int WOMEN_REFERENCE_M = 60;

    /**
     * How much nearer a women's rope is on average than the men's at the same ground, before {@link #forWomen} clamps
     * it: about where English grounds put it.
     */
    public static final double WOMEN_BROUGHT_IN_M = 8;

    /**
     * The nearest and furthest a women's rope may be, from the ICC's women's playing conditions.
     */
    public static final double WOMEN_SHORTEST_M = 55;
    public static final double WOMEN_LONGEST_M = 64;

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
     * A ground as the static data gives it, by three numbers rather than sixteen: an oval with the pitch along its
     * length or across it, and the pitch moved off its middle towards one side.
     *
     * @param straightM how far the rope is straight down the ground, beyond either end
     * @param squareM   how far it is square of the pitch, on average between the two sides
     * @param offsetM   how much nearer the rope is square on the side of bearing 90 than on the side of bearing 270, as
     *                  the pitch isn't in the middle of the ground; 0 for one that is
     * @return the rope's distance on each bearing: an ellipse through the straight and square distances, with half
     * the offset taken off towards bearing 90 and added towards 270 in proportion to how square the bearing is (near
     * enough the ellipse moved sideways, though not exactly), so that one square boundary is {@code offsetM} shorter than the other. With the
     * straight and square distances equal and no offset, it's {@link #round}
     */
    public static Boundary shaped(double straightM, double squareM, double offsetM) {
        if (straightM <= 0 || offsetM < 0 || squareM - offsetM / 2 <= 0) {
            throw new IllegalArgumentException("No rope is " + straightM + " metres straight and " + squareM
                    + " square, " + offsetM + " nearer on one side");
        }
        // Round exactly, not merely to within a rounding error, so that circular() says so
        if (straightM == squareM && offsetM == 0) {
            return round(straightM);
        }
        List<Double> radii = new ArrayList<>(BEARINGS);
        for (int i = 0; i < BEARINGS; i++) {
            double bearing = Math.toRadians(360.0 * i / BEARINGS);
            double cos = Math.cos(bearing) / straightM;
            double sin = Math.sin(bearing) / squareM;
            radii.add(1 / Math.sqrt(cos * cos + sin * sin) - offsetM / 2 * Math.sin(bearing));
        }
        return new Boundary(radii);
    }

    /**
     * @return the rope brought in for a women's match: every radius scaled alike, so that the ground keeps its shape and
     * its mean is {@link #WOMEN_BROUGHT_IN_M} nearer, then clamped to between {@link #WOMEN_SHORTEST_M} and
     * {@link #WOMEN_LONGEST_M}. Where the clamp bites on a lopsided ground, the long side comes in more than the short
     * one, as a groundsman's rope would. A round ground stays round, and the reference ground becomes the women's
     * reference.
     */
    public Boundary forWomen() {
        double mean = meanM();
        double scale = (mean - WOMEN_BROUGHT_IN_M) / mean;
        if (circular()) {
            return round(Math.clamp(mean - WOMEN_BROUGHT_IN_M, WOMEN_SHORTEST_M, WOMEN_LONGEST_M));
        }
        return new Boundary(radiiM.stream()
                .map(radius -> Math.clamp(radius * scale, WOMEN_SHORTEST_M, WOMEN_LONGEST_M))
                .toList());
    }

    /**
     * @return whether the rope is the same distance away all round
     */
    public boolean circular() {
        // Exact, as a round rope's radii are copies of one distance (see round and shaped)
        double first = radiiM.getFirst();
        for (int i = 1; i < BEARINGS; i++) {
            if (radiiM.get(i) != first) {
                return false;
            }
        }
        return true;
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
        // A round rope's own distance, which an average of its radii can miss by a rounding error
        return circular() ? radiiM.getFirst() : radiiM.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
    }
}
