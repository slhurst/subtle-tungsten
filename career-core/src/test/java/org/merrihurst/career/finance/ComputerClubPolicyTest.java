package org.merrihurst.career.finance;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ComputerClubPolicyTest {

    // A saved ledger may still hold the dividends computer clubs' owners used to take
    @Test
    void aDividendIsNoRunningCost() {
        SeasonSummary year = new SeasonSummary(1900, Map.of(LedgerCategory.GATE, 2_000L,
                LedgerCategory.DIVIDEND, -1_000L), 1_000);

        assertEquals(2_000, year.profit());
        assertEquals(1_000, year.change());
    }
}
