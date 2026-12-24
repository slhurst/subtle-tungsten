package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.engine.FollowOnRule;
import org.merrihurst.subtletungsten.model.players.Team;

/**
 * The choice between making a side follow on and batting again, when there is one.
 *
 * @param ahead       the side that may enforce it
 * @param behind      the side that may have to follow on
 * @param usersChoice whether the side ahead is the user's, who chooses for themselves
 * @param judgement   what the computer's captain of the side ahead decides, or for the user's side advises
 */
public record FollowOn(Team ahead, Team behind, boolean usersChoice, FollowOnRule.Judgement judgement) {

    /**
     * @return the side that bats next if the captain's judgement is followed
     */
    public Team batsNext() {
        return judgement.enforce() ? behind : ahead;
    }
}
