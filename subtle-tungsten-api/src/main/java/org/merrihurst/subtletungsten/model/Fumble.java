package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * A fielder's error that gave the batters runs they wouldn't otherwise have had. The runs are already in the ball's,
 * and are the batter's, as runs that come of a fielder's error off the bat are.
 * <p>
 * Neither kind ever leaves a ball worth four or six runs, so a ball of four or six off the bat is always a boundary.
 *
 * @param kind    what went wrong
 * @param fielder who made the error
 * @param runs    how many of the ball's runs it gave away
 */
public record Fumble(Kind kind, Player fielder, int runs) {

    public Fumble {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(fielder, "fielder");
        if (runs < 1) {
            throw new IllegalArgumentException("A fumble that gives nothing away isn't one");
        }
    }

    public enum Kind {
        /** The ball slipped through the fielder's hands or past their boot, and the batters took one more. */
        MISFIELD,
        /**
         * A shy at the stumps missed and nobody was backing up, so the batters ran again or it ran away for four
         * overthrows.
         */
        OVERTHROW
    }

    /**
     * @return whether the overthrows reached the rope, which counts four on top of what had been run
     */
    public boolean toTheRope() {
        return kind == Kind.OVERTHROW && runs == 4;
    }
}
