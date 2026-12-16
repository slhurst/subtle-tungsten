package org.merrihurst.subtletungsten.league.board;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReputationAwardsTest {

    @Test
    void awardWinnersAddALittleToTheirManagersReputation() {
        SeasonTargets targets = new SeasonTargets(1, 4, 0, 0);
        SeasonOutcome none = new SeasonOutcome(1, 4, 8, false, false, false, false, 0);
        assertEquals(50, Reputation.afterSeason(50, targets, none));
        assertEquals(51, Reputation.afterSeason(50, targets, none.withAwards(1)));
        assertEquals(52, Reputation.afterSeason(50, targets, none.withAwards(5)));
    }
}
