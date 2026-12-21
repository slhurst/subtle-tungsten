package org.merrihurst.career;

import org.junit.jupiter.api.Test;

import org.merrihurst.career.board.JobMarket;
import org.merrihurst.career.board.SeasonTargets;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void aBudgetTheBoardRaisedIsKeptIntoTheNextPreSeason() {
        Career career = Worlds.founded();
        int kent = career.userClub().orElseThrow();
        long raisedBudget = career.management().targetsFor(kent).orElseThrow().wageBudget() * 3;
        Career asked = withKentsBudget(career, raisedBudget, 2);
        Career set = withKentsBudget(career, raisedBudget, 0);
        PreSeasonTargets targets = new PreSeasonTargets(Worlds.CLUBS);

        long fresh = targets.apply(set, new ArrayList<>()).management().targetsFor(kent).orElseThrow().wageBudget();
        assertEquals(targets.apply(career, new ArrayList<>()).management().targetsFor(kent).orElseThrow().wageBudget(),
                fresh, "a budget the board set itself is worked out afresh");
        long balance = career.money().finances().get(kent).balance();
        assertTrue(balance > 0);
        assertEquals(Math.min(raisedBudget, fresh + balance / 2),
                targets.apply(asked, new ArrayList<>()).management().targetsFor(kent).orElseThrow().wageBudget(),
                "one it raised is kept, so far as the bank could pay for it");
    }

    private static Career withKentsBudget(Career career, long budget, int raisedIn) {
        int kent = career.userClub().orElseThrow();
        List<SeasonTargets> targets = career.management().targets().stream()
                .map(t -> t.clubId() == kent ? new SeasonTargets(kent, 1, t.cupRound(), budget, raisedIn) : t).toList();
        return career.withManagement(JobMarket.withTargets(career.management(), targets));
    }
}
