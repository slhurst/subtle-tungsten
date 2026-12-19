package org.merrihurst.career.motorsport;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.model.Contract;

/**
 * A board's wage budget has to leave room for the wages its team actually pays, or every manager is marked down for
 * it each week and is sacked by mid-season whatever the results. Cricket's clubs are held to it too; this holds the
 * core's budgets to it for a sport whose teams take no gate.
 */
class WageBudgetTest {

    @Test
    void atLeastThreeTeamsInFourStartTheirFirstSeasonWithinTheirWageBudget() {
        Career career = Careers.founded();
        List<Integer> teams = career.competition().divisions().keySet().stream().toList();
        long within = teams.stream().filter(id -> {
            long bill = career.market().contracts().stream().filter(c -> c.clubId() == id)
                    .mapToLong(Contract::annualWage).sum();
            return bill <= career.management().targetsFor(id).orElseThrow().wageBudget();
        }).count();
        assertTrue(within * 4 >= teams.size() * 3L, within + " of " + teams.size() + " teams are within budget");
    }
}
