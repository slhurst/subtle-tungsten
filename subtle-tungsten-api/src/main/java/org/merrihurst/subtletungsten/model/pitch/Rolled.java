package org.merrihurst.subtletungsten.model.pitch;

import java.util.Objects;

/**
 * A captain's choice of roller, which is saved with their innings, as it can't be worked out again from the balls.
 *
 * @param over    how many overs of the innings had been bowled when it was made, so 0 before the innings
 * @param elapsed how much of the match's time had gone by then, in overs, as {@code Match.oversElapsed} counts it
 * @param roller  what they chose, which may be {@link Roller#NONE}
 */
public record Rolled(int over, int elapsed, Roller roller) {
    public Rolled {
        Objects.requireNonNull(roller, "roller");
        if (over < 0 || elapsed < over) {
            throw new IllegalArgumentException("Rolled after " + over + " overs of the innings, but " + elapsed
                    + " of the match");
        }
    }
}
