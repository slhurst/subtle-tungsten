package org.merrihurst.subtletungsten.model.field;

/**
 * How far from the bat a fielder stands, which decides what they're there for.
 */
public enum Depth {
    /** Within about 15 yards, to catch. The slips and gully count as close, although they stand back to pace. */
    CLOSE,
    /** Inside the 30-yard circle, to save the single. */
    RING,
    /** On or near the rope, outside the circle, to save the boundary. */
    DEEP
}
