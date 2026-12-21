package org.merrihurst.career;

import org.junit.jupiter.api.Test;

import org.merrihurst.career.board.JobMarket;
import org.merrihurst.career.board.SeasonTargets;
import org.merrihurst.career.commerce.FinanceDesk;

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
    void theUsersBudgetIsntCutWhileTheirBooksAreForecastInCredit() {
        Career career = Worlds.founded();
        int kent = career.userClub().orElseThrow();
        assertTrue(FinanceDesk.spring(career, kent) > 0);
        long last = career.management().targetsFor(kent).orElseThrow().wageBudget() * 3;
        Career next = new PreSeasonTargets(Worlds.CLUBS).apply(withKentsBudget(career, last, 0), new ArrayList<>());
        assertEquals(last, next.management().targetsFor(kent).orElseThrow().wageBudget());
    }

    @Test
    void aComputerClubsBudgetIsWorkedOutAfresh() {
        Career career = Worlds.founded();
        PreSeasonTargets targets = new PreSeasonTargets(Worlds.CLUBS);
        int other = career.competition().divisions().keySet().stream()
                .filter(id -> id != career.userClub().orElseThrow()).findFirst().orElseThrow();
        long fresh = targets.apply(career, new ArrayList<>()).management().targetsFor(other).orElseThrow().wageBudget();
        List<SeasonTargets> doubled = career.management().targets().stream()
                .map(t -> t.clubId() == other ? new SeasonTargets(other, 1, t.cupRound(), fresh * 2) : t).toList();
        Career set = career.withManagement(JobMarket.withTargets(career.management(), doubled));
        assertEquals(fresh, targets.apply(set, new ArrayList<>()).management().targetsFor(other).orElseThrow()
                .wageBudget());
    }

    @Test
    void aRaiseOfAClubTheUserHasLeftIsKeptSoFarAsItsBankCouldPayForIt() {
        Career career = Worlds.founded();
        PreSeasonTargets targets = new PreSeasonTargets(Worlds.CLUBS);
        int other = career.competition().divisions().keySet().stream()
                .filter(id -> id != career.userClub().orElseThrow()
                        && career.money().finances().get(id).balance() > 0).findFirst().orElseThrow();
        long fresh = targets.apply(career, new ArrayList<>()).management().targetsFor(other).orElseThrow().wageBudget();
        long balance = career.money().finances().get(other).balance();
        List<SeasonTargets> raised = career.management().targets().stream()
                .map(t -> t.clubId() == other ? new SeasonTargets(other, 1, t.cupRound(), fresh * 3, 2) : t).toList();
        Career set = career.withManagement(JobMarket.withTargets(career.management(), raised));
        assertEquals(Math.min(fresh * 3, fresh + balance / 2),
                targets.apply(set, new ArrayList<>()).management().targetsFor(other).orElseThrow().wageBudget());
    }

    private static Career withKentsBudget(Career career, long budget, int raisedIn) {
        int kent = career.userClub().orElseThrow();
        List<SeasonTargets> targets = career.management().targets().stream()
                .map(t -> t.clubId() == kent ? new SeasonTargets(kent, 1, t.cupRound(), budget, raisedIn) : t).toList();
        return career.withManagement(JobMarket.withTargets(career.management(), targets));
    }
}
