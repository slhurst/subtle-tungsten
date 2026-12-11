package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.league.finance.GroundRequirement;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;

import java.util.Map;
import java.util.Objects;

/**
 * The least ground each division will accept from a club promoted into it.
 *
 * @param requirements by division; a division with none accepts any ground
 */
public record GroundGrading(Map<Division, GroundRequirement> requirements) {

    public static final GroundGrading STANDARD = new GroundGrading(Map.of(
            Division.ONE, new GroundRequirement(12_000, true, 4),
            Division.TWO, new GroundRequirement(8_000, true, 3),
            Division.THREE, new GroundRequirement(5_000, false, 3),
            Division.FOUR, new GroundRequirement(2_500, false, 2)));

    public GroundGrading {
        requirements = Map.copyOf(requirements);
    }

    /**
     * @return what the division asks of a ground, which a computer club builds towards before it's promoted
     */
    public GroundRequirement requirementOf(Division division) {
        return requirements.getOrDefault(division, GroundRequirement.NONE);
    }

    public boolean meets(Ground ground, Division division) {
        Objects.requireNonNull(ground, "ground");
        GroundRequirement needed = requirements.get(division);
        return needed == null
                || ground.capacity() >= needed.capacity()
                && (ground.floodlights() || !needed.floodlights())
                && ground.pavilion() >= needed.pavilion();
    }
}
