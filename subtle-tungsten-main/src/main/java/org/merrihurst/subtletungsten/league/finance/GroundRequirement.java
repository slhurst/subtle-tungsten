package org.merrihurst.subtletungsten.league.finance;

/**
 * What a ground needs, for a computer club to build towards. Ground grading sets these.
 */
public record GroundRequirement(int capacity, boolean floodlights, int pavilion) {
    public static final GroundRequirement NONE = new GroundRequirement(0, false, 0);
}
