package org.merrihurst.subtletungsten.league.finance;

/**
 * What a ground needs: the least a division accepts of a promoted club (see {@code GroundGrading}), and what a
 * computer club builds towards.
 *
 * @param pavilion the lowest pavilion standard, from 1 to 5
 */
public record GroundRequirement(int capacity, boolean floodlights, int pavilion) {
    public static final GroundRequirement NONE = new GroundRequirement(0, false, 0);
}
