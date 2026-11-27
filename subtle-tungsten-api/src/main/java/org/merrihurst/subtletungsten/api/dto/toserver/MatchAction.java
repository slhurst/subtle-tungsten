package org.merrihurst.subtletungsten.api.dto.toserver;

/**
 * A request about the innings in progress that needs nothing but the match, e.g. to bowl the next over with an
 * automatically chosen bowler, or to declare.
 */
public class MatchAction {
    public Long matchId;

    public MatchAction() {}
}
