package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;
import java.util.Objects;

/**
 * A club's home ground, as it is now: the static data says how it starts, and a career builds on it.
 *
 * @param clubId           the club that plays there
 * @param pavilion         the pavilion's standard, from 1 (a shed) to 5
 * @param pitchLeaning     the sort of pitch the ground tends to produce
 * @param boundary         where the rope is
 */
public record Ground(int clubId, String name, List<Stand> stands, boolean floodlights, int pavilion,
                     int hospitalityBoxes, PitchType pitchLeaning, Boundary boundary) {
    public Ground {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(pitchLeaning, "pitchLeaning");
        Objects.requireNonNull(boundary, "boundary");
        stands = List.copyOf(stands);
    }

    /**
     * A home that isn't a cricket ground, for a sport whose clubs keep one, such as a team's factory. Its pitch and rope
     * are cricket's reference ones, which nothing of another sport reads, so that such a sport needn't name cricket's
     * types; they go once the ground's cricket is a sport's own (see {@code docs/sports-framework.md}).
     */
    public static Ground venue(int clubId, String name, List<Stand> stands) {
        return new Ground(clubId, name, stands, false, 1, 0, PitchType.BALANCED, Boundary.REFERENCE);
    }

    /**
     * A ground whose rope is the same distance away all round.
     */
    public Ground(int clubId, String name, List<Stand> stands, boolean floodlights, int pavilion,
                  int hospitalityBoxes, PitchType pitchLeaning, int boundaryMetres) {
        this(clubId, name, stands, floodlights, pavilion, hospitalityBoxes, pitchLeaning,
                Boundary.round(boundaryMetres));
    }

    /**
     * @return how far the rope is on average, to the nearest metre, for whatever has room for only one distance, such
     * as a page's summary or a 3D page too old to draw the rope's shape
     */
    public int boundaryMetres() {
        return (int) Math.round(boundary.meanM());
    }

    public int capacity() {
        return stands.stream().mapToInt(Stand::capacity).sum();
    }
}
