package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Match;

/**
 * What the computer's captain can see of where a match has got to, from which it judges the conditions. It's
 * deliberately not the pitch itself.
 *
 * @param progress       how far through its scheduled time the match is, from 0 at the start to 1 at the end
 * @param firstSession   whether the next over is in the first session of a day, when there's moisture in the pitch
 */
public record MatchStage(double progress, boolean firstSession) {

    /**
     * The stage to assume when an innings isn't part of a match, such as in the batch simulator: halfway, and not in
     * any particular session, so it favours neither seam nor spin.
     */
    public static final MatchStage NO_MATCH = new MatchStage(0.5, false);

    public static MatchStage of(Match match) {
        return new MatchStage(match.progress(), match.isFirstSessionOfDay());
    }
}
