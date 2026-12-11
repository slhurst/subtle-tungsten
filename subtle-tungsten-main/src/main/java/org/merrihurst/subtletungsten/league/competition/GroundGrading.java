package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;

import java.util.Map;
import java.util.Objects;

/**
 * The least ground each division will accept from a club promoted into it.
 *
 * @param requirements by division; a division with none accepts any ground
 */
public record GroundGrading(Map<Division, Requirement> requirements) {

    /**
     * @param capacity   the fewest the ground must hold
     * @param pavilion   the lowest pavilion standard, from 1 to 5
     */
    public record Requirement(int capacity, boolean floodlights, int pavilion) {
    }

    public static final GroundGrading STANDARD = new GroundGrading(Map.of(
            Division.ONE, new Requirement(12_000, true, 4),
            Division.TWO, new Requirement(8_000, true, 3),
            Division.THREE, new Requirement(5_000, false, 3),
            Division.FOUR, new Requirement(2_500, false, 2)));

    public GroundGrading {
        requirements = Map.copyOf(requirements);
    }

    public boolean meets(Ground ground, Division division) {
        Objects.requireNonNull(ground, "ground");
        Requirement needed = requirements.get(division);
        return needed == null
                || ground.capacity() >= needed.capacity()
                && (ground.floodlights() || !needed.floodlights())
                && ground.pavilion() >= needed.pavilion();
    }
}
