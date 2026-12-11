package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;
import java.util.Objects;

/**
 * A club's home ground, as it is now: the static data says how it starts, and a career builds on it.
 *
 * @param clubId           the club that plays there
 * @param pavilion         the pavilion's standard, from 1 (a shed) to 5
 * @param pitchLeaning     the sort of pitch the ground tends to produce
 * @param boundaryMetres   how far the boundary is
 */
public record Ground(int clubId, String name, List<Stand> stands, boolean floodlights, int pavilion,
                     int hospitalityBoxes, PitchType pitchLeaning, int boundaryMetres) {
    public Ground {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(pitchLeaning, "pitchLeaning");
        stands = List.copyOf(stands);
    }

    public int capacity() {
        return stands.stream().mapToInt(Stand::capacity).sum();
    }
}
