package org.merrihurst.subtletungsten.league.finance;

import java.util.Map;

/**
 * A financial year's money, the season's weeks and the winter after them, added up by category.
 *
 * @param totals         negative for a cost, as ledger entries are
 * @param closingBalance the balance after the year's last entry
 */
public record SeasonSummary(int season, Map<LedgerCategory, Long> totals, long closingBalance) {
    public SeasonSummary {
        totals = Map.copyOf(totals);
    }

    /**
     * @return what came in that counts as earnings
     */
    public long income() {
        return sum(true, true);
    }

    /**
     * @return the running costs, as a negative sum
     */
    public long costs() {
        return sum(false, true);
    }

    public long profit() {
        return income() + costs();
    }

    /**
     * @return what borrowing, repaying and building did to the cash
     */
    public long buildingAndLoans() {
        return sum(true, false) + sum(false, false);
    }

    public long change() {
        return profit() + buildingAndLoans();
    }

    private long sum(boolean income, boolean earnings) {
        return totals.entrySet().stream()
                .filter(e -> e.getKey().income() == income && e.getKey().earnings() == earnings)
                .mapToLong(Map.Entry::getValue)
                .sum();
    }
}
