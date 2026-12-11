package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Objects;

/**
 * A club changing division between seasons.
 */
public record ClubMove(int clubId, Division from, Division to, Reason reason) {
    public enum Reason {
        PROMOTED,
        RELEGATED,
        /** Moved across the National League to even up its two regions. */
        REGION_TRANSFER
    }

    public ClubMove {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(reason, "reason");
    }
}
