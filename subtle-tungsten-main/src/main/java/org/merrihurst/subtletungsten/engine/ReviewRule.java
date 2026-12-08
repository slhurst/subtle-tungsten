package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Appeal;

/**
 * When the computer's captain asks for a review. It knows only what the user would: how doubtful its players are, and
 * how many reviews it has left.
 */
public final class ReviewRule {
    /** How doubtful the players must be to review while they have reviews to spare. */
    static final int DOUBT_TO_REVIEW = 60;
    /** How doubtful they must be to risk their last one. */
    static final int DOUBT_TO_RISK_THE_LAST = 75;

    private ReviewRule() {
    }

    /**
     * @param doubt      the {@linkplain Appeal#doubt() doubt} about the decision
     * @param left       the reviews the side has left
     * @param lastWicket whether the decision ends the side's innings, so there's nothing to save a review for
     */
    public static boolean reviews(int doubt, int left, boolean lastWicket) {
        return left > 0 && (lastWicket || doubt >= (left == 1 ? DOUBT_TO_RISK_THE_LAST : DOUBT_TO_REVIEW));
    }
}
