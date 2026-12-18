package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.persistence.LedgerLines;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LedgerHistoryTest {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .addModule(LedgerLines.module(List.of(LedgerCategory.values())))
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    private static final Ledger LEDGER = Ledger.opening(100)
            .post(1900, 1, List.of(new Cash(LedgerCategory.GATE, 50, "Gate"),
                    new Cash(LedgerCategory.BORROWING, 1_000, "Bank loan")))
            .post(1901, 1, List.of(new Cash(LedgerCategory.WAGES, 30, "Wages"),
                    new Cash(LedgerCategory.LOAN_INTEREST, 5, "Loan interest")))
            .post(1902, 1, List.of(new Cash(LedgerCategory.GATE, 7, "Gate")));

    @Test
    void archivedSeasonsKeepTheirTotalsAndBalances() {
        Ledger archived = LEDGER.archive(1902);

        assertEquals(LEDGER.balance(), archived.balance());
        assertEquals(1, archived.entries().size());
        assertEquals(LEDGER.seasons(), archived.seasons());
        assertEquals(50, archived.total(1900, LedgerCategory.GATE));
        assertEquals(List.of(1150L, 1115L, 1122L),
                archived.seasons().stream().map(SeasonSummary::closingBalance).toList());
        // Archiving again, a week later, changes nothing
        assertEquals(archived, archived.archive(1902));
    }

    @Test
    void borrowingIsNoProfit() {
        SeasonSummary first = LEDGER.seasons().getFirst();

        assertEquals(50, first.profit());
        assertEquals(1_000, first.buildingAndLoans());
        assertEquals(1_050, first.change());
        assertEquals(-35, LEDGER.seasons().get(1).costs());
    }

    @Test
    void droppingLinesDropsTheHistoryToo() {
        assertTrue(LEDGER.archive(1902).compact(Integer.MAX_VALUE).seasons().isEmpty());
    }

    @Test
    void olderSavesLoadWithoutHistoryRatesOrBalances() {
        Ledger ledger = MAPPER.readValue("{\"balance\":5,\"entries\":[]}", Ledger.class);
        BankLoan loan = MAPPER.readValue(
                "{\"id\":1,\"principal\":100,\"repayment\":10,\"weeksLeft\":5,\"outstanding\":90}", BankLoan.class);
        Administration administration = MAPPER.readValue("{\"season\":1900,\"week\":52}", Administration.class);

        assertEquals(List.of(), ledger.history());
        assertEquals(BankLoan.ORIGINAL_RATE, loan.rate());
        assertEquals(new Administration(1900, 52), administration);
    }

    @Test
    void newLoansChargeTheCurrentRateUntilTheyAreRepaid() {
        BankLoan loan = BankLoan.of(1_000_000, 10);

        assertEquals(BankLoan.ANNUAL_RATE, loan.paid().rate());
        assertEquals(Math.round(1_000_000 * BankLoan.ANNUAL_RATE / Ledger.WEEKS), loan.interestDue());
        assertTrue(loan.interestToCome() > 600_000 && loan.interestToCome() < 800_000,
                "interest " + loan.interestToCome());
    }
}
