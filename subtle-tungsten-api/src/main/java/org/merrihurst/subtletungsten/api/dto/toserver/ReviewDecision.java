package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;

/**
 * The user's choice between reviewing the umpire's decision and accepting it.
 */
public class ReviewDecision {
    public Long matchId;
    /** Whether to ask for a review */
    public Boolean review;

    /** What the page is showing */
    public Position position;

    public ReviewDecision() {}
}
