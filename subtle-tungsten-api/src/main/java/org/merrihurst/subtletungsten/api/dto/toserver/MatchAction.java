package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;

/**
 * A request about the innings in progress that needs nothing but the match, e.g. to bowl the next over with an
 * automatically chosen bowler, or to declare.
 */
public class MatchAction {
    public Long matchId;

    /** What the page is showing */
    public Position position;

    public MatchAction() {}
}
