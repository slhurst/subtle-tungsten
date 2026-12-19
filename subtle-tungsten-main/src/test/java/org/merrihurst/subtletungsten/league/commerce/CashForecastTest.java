package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.service.FinanceService;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.finance.Administration;
import org.merrihurst.subtletungsten.league.finance.BankLoan;
import org.merrihurst.subtletungsten.league.finance.Cash;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.TierEconomics;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CashForecastTest {

    private static final Career START = Worlds.founded();
    private static final int CLUB = START.userClub().orElseThrow();
    private static final TierEconomics TIER = TierEconomics.of(START.competition().divisions().get(CLUB));

    private static Career withFinances(ClubFinances finances) {
        Map<Integer, ClubFinances> all = new HashMap<>(START.money().finances());
        all.put(CLUB, finances);
        return START.withMoney(START.money().withFinances(all));
    }

    @Test
    void everyWeekUntilTheNextSeasonIsForecast() {
        Career career = withFinances(ClubFinances.opening(CLUB, 1_000_000)
                .withLoans(List.of(BankLoan.of(500_000, 10))));
        FinanceService.Report report = FinanceService.report(career);
        List<CashForecast.Week> weeks = report.upcoming();

        assertEquals(Math.max(1, career.week()), weeks.getFirst().week());
        assertEquals(Ledger.WEEKS, weeks.getLast().week());
        long balance = 1_000_000;
        for (CashForecast.Week week : weeks) {
            balance += week.gates() + week.income() + week.sponsors() + week.merit() - week.wages()
                    - week.running() - week.loans() - week.travel();
            assertEquals(balance, week.balance());
            assertTrue(week.loans() > 0);
        }
        assertEquals(balance, report.spring());
        assertTrue(report.lowPoint().orElseThrow().balance() <= balance);
        assertTrue(report.week().isEmpty());
    }

    @Test
    void onceTheSeasonIsPlayedOnlyTheWinterAndTheMeritPaymentAreToCome() {
        Career held = Worlds.endOfFirstSeason();

        List<CashForecast.Week> weeks = CashForecast.weeks(held, held.userClub().orElseThrow());

        assertEquals(held.week(), weeks.getFirst().week());
        assertEquals(Ledger.WEEKS, weeks.getLast().week());
        assertTrue(weeks.stream().allMatch(w -> w.gates() == 0));
        assertEquals(weeks.getFirst().merit(), weeks.stream().mapToLong(CashForecast.Week::merit).sum());
    }

    @Test
    void theLowestBalanceCountsNoMeritPayment() {
        FinanceService.Report report = FinanceService.report(Worlds.endOfFirstSeason());

        FinanceService.LowPoint low = report.lowPoint().orElseThrow();

        long merit = report.upcoming().stream().mapToLong(CashForecast.Week::merit).sum();
        assertTrue(low.balance() <= report.spring() - merit);
    }

    @Test
    void anOlderSavesAdministrationIsWorkedOutFromTheLedger() {
        Ledger ledger = Ledger.opening(0)
                .post(1900, 30, List.of(new Cash(LedgerCategory.CENTRAL, 100, "Central money"),
                        new Cash(LedgerCategory.WAGES, 3_000_000, "Wages")))
                .post(1900, 24, List.of(new Cash(LedgerCategory.MERIT, 500, "Merit payment")));
        ClubFinances finances = new ClubFinances(CLUB, ledger, List.of(), null, new Administration(1900, 30));

        FinanceService.Insolvency insolvency = FinanceService.insolvency(finances, TIER).orElseThrow();

        assertEquals(-2_999_900, insolvency.balance());
        assertEquals(TIER.overdraft(), insolvency.overdraft());
        assertEquals(100, insolvency.income());
        assertEquals(3_000_000, insolvency.costs());
        assertEquals(3_000_000, insolvency.wages());
        assertTrue(insolvency.winter());
    }

    @Test
    void theLatestSettledWeekHasItsOwnProfitAndLoss() {
        Ledger ledger = Ledger.opening(0)
                .post(1900, 1, List.of(new Cash(LedgerCategory.CENTRAL, 100, "Central money")))
                .post(1900, 2, List.of(new Cash(LedgerCategory.CENTRAL, 100, "Central money"),
                        new Cash(LedgerCategory.WAGES, 250, "Wages")));

        FinanceService.Week week = FinanceService.latestWeek(ledger).orElseThrow();

        assertEquals(2, week.week());
        assertEquals(-150, week.totals().profit());
    }
}
