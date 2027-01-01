package org.merrihurst.subtletungsten.engine.moment;

import java.util.Objects;

/**
 * A ball worth more than a line of commentary: one the page may stop to show.
 *
 * @param kind   what makes it one. A ball that is several things has the kind listed first in {@link Kind}
 * @param weight from 0 to 100, how much it matters, which a {@link MomentThreshold} is compared with
 * @param celebration who has something to celebrate once the ball is done with, which its script shows
 */
public record Moment(Kind kind, int weight, Celebration celebration) {

    public static final int MAX_WEIGHT = 100;

    /**
     * What a moment is, the most telling first: a six that wins the match is a {@link #RESULT}.
     */
    public enum Kind {
        /** The winning runs, or the final wicket of the match. */
        RESULT,
        /** The ball that breaks one of a career's records. */
        RECORD,
        /** The run that brings up a fifty or a hundred, or a bowler's fifth wicket of the innings. */
        MILESTONE,
        /** A decision either side sent upstairs, whatever came of it. */
        REVIEW,
        /** A ball that hurts the batter, who retires. */
        INJURY,
        /** Any dismissal. */
        WICKET,
        /** A six off the bat. */
        SIX,
        /** A four off the bat. */
        FOUR,
        /** A dropped catch or a missed stumping. */
        DROPPED,
        /** A ball that swung the chances of the result, and is nothing else. */
        SWING
    }

    /**
     * What a ball is the occasion for, beyond what happened off it. A ball that is several has the one listed last:
     * the hundred that wins the match is a win.
     */
    public enum Celebration {
        /** Nothing more than the ball itself, which a wicket's fielders celebrate anyway. */
        NONE,
        /** The striker has reached a fifty or a hundred. */
        BATTING_MILESTONE,
        /** The bowler has a fifth wicket of the innings. */
        BOWLING_MILESTONE,
        /** A batter, a partnership or the batting side has gone past the record. */
        BATTING_RECORD,
        /** The bowler has the best figures there have been. */
        BOWLING_RECORD,
        /** The batting side has won the match. */
        BATTING_WIN,
        /** The fielding side has won the match. */
        FIELDING_WIN
    }

    /**
     * A moment with nothing to celebrate but the ball itself.
     */
    public Moment(Kind kind, int weight) {
        this(kind, weight, Celebration.NONE);
    }

    public Moment {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(celebration, "celebration");
        if (weight < 0 || weight > MAX_WEIGHT) {
            throw new IllegalArgumentException("A moment's weight runs from 0 to " + MAX_WEIGHT + ", not " + weight);
        }
    }
}
