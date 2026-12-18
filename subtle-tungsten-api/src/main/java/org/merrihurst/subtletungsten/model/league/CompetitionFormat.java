package org.merrihurst.subtletungsten.model.league;

/**
 * The three formats every pair of clubs in a division meets in.
 */
public enum CompetitionFormat {
    FOUR_DAY, ONE_DAY, T20;

    /**
     * Whether a match in the format can be drawn. A multi-day match that isn't finished is a draw, and a limited-overs
     * one is a no result instead.
     */
    public boolean canBeDrawn() {
        return this == FOUR_DAY;
    }
}
