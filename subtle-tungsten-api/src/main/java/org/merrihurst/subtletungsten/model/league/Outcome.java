package org.merrihurst.subtletungsten.model.league;

/**
 * How a fixture ended.
 */
public enum Outcome {
    HOME_WIN,
    AWAY_WIN,
    TIE,
    /** A multi-day match that was played but not won, including one abandoned after play started. */
    DRAW,
    /** A limited-overs match with some play but too little for a result. */
    NO_RESULT,
    /** Washed out without a ball bowled. */
    ABANDONED
}
