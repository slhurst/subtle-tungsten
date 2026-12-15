package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComputerClubPolicyTest {

    @Test
    void ownersTakeHalfOfWhatIsAboveTwoSeasonsWages() {
        Optional<Cash> dividend = ComputerClubPolicy.dividend(ClubFinances.opening(1, 30_000_000), 10_000_000);

        assertEquals(Optional.of(new Cash(LedgerCategory.DIVIDEND, 5_000_000, "Dividend to the owners")), dividend);
    }

    @Test
    void aClubWithinItsReserveKeepsItsMoney() {
        assertTrue(ComputerClubPolicy.dividend(ClubFinances.opening(1, 20_000_000), 10_000_000).isEmpty());
        assertTrue(ComputerClubPolicy.dividend(ClubFinances.opening(1, -1_000_000), 10_000_000).isEmpty());
    }

    @Test
    void aClubWithNoWageBillPaysNoDividend() {
        assertTrue(ComputerClubPolicy.dividend(ClubFinances.opening(1, 30_000_000), 0).isEmpty());
    }

    @Test
    void aClubInDebtOrAdministrationPaysNoDividend() {
        ClubFinances rich = ClubFinances.opening(1, 30_000_000);

        assertTrue(ComputerClubPolicy.dividend(rich.withLoans(List.of(BankLoan.of(1_000_000, 10))), 1_000_000)
                .isEmpty());
        assertTrue(ComputerClubPolicy.dividend(rich.withAdministration(new Administration(1900, 1)), 1_000_000)
                .isEmpty());
    }

    @Test
    void aDividendLeavesASeasonsWagesToSpendOnTheGroundAndStaff() {
        ClubFinances rich = ClubFinances.opening(1, 50_000_000);
        long wages = 10_000_000;
        Cash dividend = ComputerClubPolicy.dividend(rich, wages).orElseThrow();
        ClubFinances paid = rich.withLedger(rich.ledger().post(1900, Ledger.WEEKS, List.of(dividend)));

        assertTrue(ComputerClubPolicy.surplus(paid, wages) >= wages);
    }

    @Test
    void aDividendIsNoRunningCost() {
        SeasonSummary year = new SeasonSummary(1900, Map.of(LedgerCategory.GATE, 2_000L,
                LedgerCategory.DIVIDEND, -1_000L), 1_000);

        assertEquals(2_000, year.profit());
        assertEquals(1_000, year.change());
    }
}
