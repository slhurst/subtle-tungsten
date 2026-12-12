package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A board's wage budget has to leave room for the wages its club actually pays, or every manager is marked down for
 * it each week and is sacked by mid-season whatever the results.
 */
class WageBudgetTest {

    @Test
    void atLeastHalfTheClubsStartTheirFirstSeasonWithinTheirWageBudget() {
        Career career = Worlds.founded();
        List<Integer> clubs = career.competition().divisions().keySet().stream().toList();
        long within = clubs.stream().filter(id -> {
            long bill = career.market().contracts().stream().filter(c -> c.clubId() == id)
                    .mapToLong(c -> c.annualWage()).sum();
            return bill <= career.management().targetsFor(id).orElseThrow().wageBudget();
        }).count();
        assertTrue(within * 2 >= clubs.size(), within + " of " + clubs.size() + " clubs are within budget");
    }
}
