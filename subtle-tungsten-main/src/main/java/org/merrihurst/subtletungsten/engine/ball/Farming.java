package org.merrihurst.subtletungsten.engine.ball;

/**
 * How a set batter with a tailender at the other end runs, to keep as much of the bowling as they can (see
 * {@code StrikeFarming}). Only the attribute-based calculator models it.
 */
public enum Farming {
    /** Runs as usual. */
    NONE,
    /** Early in the over, turns down a single, which would leave the tailender on strike. */
    REFUSE_SINGLES,
    /** At the end of the over, looks for a single, which would keep the strike for the next one. */
    LOOK_FOR_ONE
}
