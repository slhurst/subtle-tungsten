package org.merrihurst.career.finance;

/**
 * What a ground needs: the least a division accepts of a promoted club (see {@code GroundGrading}), and what a
 * computer club builds towards.
 *
 * @param facilities the lowest standard of the club's own facilities (see {@link org.merrihurst.career.model.Ground}),
 *                   from 1 to 5
 */
public record GroundRequirement(int capacity, boolean floodlights, int facilities) {
    public static final GroundRequirement NONE = new GroundRequirement(0, false, 0);
}
