package org.merrihurst.subtletungsten.engine.moment;

import java.util.Objects;

/**
 * A ball worth more than a line of commentary: one the page may stop to show.
 *
 * @param kind   what makes it one. A ball that is several things has the kind listed first in {@link Kind}
 * @param weight from 0 to 100, how much it matters, which a {@link MomentThreshold} is compared with
 */
public record Moment(Kind kind, int weight) {

    public static final int MAX_WEIGHT = 100;

    /**
     * What a moment is, the most telling first: a six that wins the match is a {@link #RESULT}.
     */
    public enum Kind {
        /** The winning runs, or the final wicket of the match. */
        RESULT,
        /** The run that brings up a fifty or a hundred, or a bowler's fifth wicket of the innings. */
        MILESTONE,
        /** A decision either side sent upstairs, whatever came of it. */
        REVIEW,
        /** Any dismissal. */
        WICKET,
        /** A six off the bat. */
        SIX,
        /** A four off the bat. */
        FOUR,
        /** A dropped catch or a missed stumping. */
        DROPPED
    }

    public Moment {
        Objects.requireNonNull(kind, "kind");
        if (weight < 0 || weight > MAX_WEIGHT) {
            throw new IllegalArgumentException("A moment's weight runs from 0 to " + MAX_WEIGHT + ", not " + weight);
        }
    }
}
