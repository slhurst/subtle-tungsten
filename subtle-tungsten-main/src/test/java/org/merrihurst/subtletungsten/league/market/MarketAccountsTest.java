package org.merrihurst.subtletungsten.league.market;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.WeekAccounts;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Stand;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MarketAccountsTest {

    private static final Ground GROUND = new Ground(1, "Meadow", List.of(new Stand("North", 1_000)), false, 1, 0,
            PitchType.BALANCED, 70);
    private static final int LENT = 3;

    private static MarketWorld world() {
        MarketWorld world = new MarketWorld().club(1, Division.ONE).club(2, Division.FOUR).squad(1, 76).squad(2, 56);
        world.loans.add(new PlayerLoan(LENT, 1, 2, 0, 20, 50, 0, true));
        return world;
    }

    private static WeekAccounts accounts(int clubId, int week) {
        return WeekAccounts.of(2000, week, clubId == 1 ? Division.ONE : Division.FOUR, GROUND);
    }

    private static long total(WeekAccounts accounts, LedgerCategory category) {
        return accounts.other().stream().filter(c -> c.category() == category).mapToLong(Cash::amount).sum();
    }

    @Test
    void theBorrowersShareOfAWageGoesFromOneClubToTheOther() {
        MarketBook book = world().open(3);
        long share = book.contract(LENT).orElseThrow().annualWage() / 2;
        long weekly = Ledger.weeklyShare(share, 3);
        assertTrue(weekly > 0);
        WeekAccounts parent = MarketAccounts.apply(accounts(1, 3), book, 1, List.of());
        WeekAccounts borrower = MarketAccounts.apply(accounts(2, 3), book, 2, List.of());
        assertEquals(weekly, total(parent, LedgerCategory.LOAN_WAGE_IN));
        assertEquals(0, total(parent, LedgerCategory.LOAN_WAGE_OUT));
        assertEquals(weekly, total(borrower, LedgerCategory.LOAN_WAGE_OUT));
        assertEquals(0, total(borrower, LedgerCategory.LOAN_WAGE_IN));
    }

    @Test
    void wagesAreOfTheContractsAClubHoldsIncludingThoseLentOut() {
        MarketBook book = world().open(3);
        WeekAccounts parent = MarketAccounts.apply(accounts(1, 3), book, 1, List.of());
        WeekAccounts borrower = MarketAccounts.apply(accounts(2, 3), book, 2, List.of());
        assertEquals(20, parent.contracts().size());
        assertTrue(parent.contracts().stream().anyMatch(c -> c.playerId() == LENT));
        assertEquals(20, borrower.contracts().size());
        assertFalse(borrower.contracts().stream().anyMatch(c -> c.playerId() == LENT));
        assertFalse(parent.assets().isEmpty());
        assertFalse(parent.assets().stream().anyMatch(a -> a.playerId() == LENT));
    }

    @Test
    void aLoanPaysNothingOutsideItsWeeksOrTheSeason() {
        MarketBook book = world().open(3);
        assertEquals(0, total(MarketAccounts.apply(accounts(1, 21), book, 1, List.of()), LedgerCategory.LOAN_WAGE_IN));
        assertEquals(0, total(MarketAccounts.apply(accounts(1, 30), book, 1, List.of()), LedgerCategory.LOAN_WAGE_IN));
    }

    @Test
    void feesAreInForTheSellerAndOutForTheBuyer() {
        MarketBook book = world().open(0);
        List<Deal> deals = List.of(
                new Deal(DealType.TRANSFER, 5, 1, 2, 90_000, 1),
                new Deal(DealType.LOAN, 6, 1, 2, 4_000, 1),
                new Deal(DealType.TRANSFER, 25, 2, 3, 7_000, 1),
                new Deal(DealType.RENEWAL, 7, 1, 1, 0, 1));
        WeekAccounts seller = MarketAccounts.apply(accounts(1, 1), book, 1, deals);
        WeekAccounts buyer = MarketAccounts.apply(accounts(2, 1), book, 2, deals);
        assertEquals(90_000, total(seller, LedgerCategory.TRANSFER_FEE_IN));
        assertEquals(4_000, total(seller, LedgerCategory.LOAN_FEE_IN));
        assertEquals(0, total(seller, LedgerCategory.TRANSFER_FEE_OUT));
        assertEquals(90_000, total(buyer, LedgerCategory.TRANSFER_FEE_OUT));
        assertEquals(4_000, total(buyer, LedgerCategory.LOAN_FEE_OUT));
        assertEquals(7_000, total(buyer, LedgerCategory.TRANSFER_FEE_IN));
    }

    @Test
    void whatIsAlreadyInTheWeekIsKept() {
        MarketBook book = world().open(3);
        WeekAccounts before = accounts(1, 3).withOther(List.of(new Cash(LedgerCategory.CUP_PRIZE, 500, "Cup")));
        assertEquals(500, total(MarketAccounts.apply(before, book, 1, List.of()), LedgerCategory.CUP_PRIZE));
    }
}
