package org.merrihurst.subtletungsten.league.finance;

import java.util.ArrayList;
import java.util.List;

/**
 * A club's bank balance and the weekly entries that made it.
 *
 * @param balance in pounds, negative when overdrawn
 * @param entries oldest first; old seasons' may have been dropped (see {@link #compact})
 */
public record Ledger(long balance, List<LedgerEntry> entries) {
    /**
     * The weeks in a financial year: the season's, then the off-season's.
     */
    public static final int WEEKS = 52;

    public Ledger {
        entries = List.copyOf(entries);
    }

    public static Ledger opening(long balance) {
        return new Ledger(balance, List.of());
    }

    /**
     * @return a ledger with the money posted to it; nothing is entered for nothing
     */
    public Ledger post(int season, int week, List<Cash> cash) {
        List<LedgerEntry> added = new ArrayList<>(entries);
        long total = balance;
        for (Cash item : cash) {
            if (item.amount() == 0) {
                continue;
            }
            long signed = item.category().income() ? item.amount() : -item.amount();
            added.add(new LedgerEntry(season, week, item.category(), signed, item.note()));
            total += signed;
        }
        return new Ledger(total, added);
    }

    /**
     * @return the sum of a season's entries in a category, negative for a cost
     */
    public long total(int season, LedgerCategory category) {
        return entries.stream()
                .filter(e -> e.season() == season && e.category() == category)
                .mapToLong(LedgerEntry::amount)
                .sum();
    }

    /**
     * Drops the lines of old seasons, which keeps a long career's save small. The balance stays as it is.
     */
    public Ledger compact(int firstSeasonKept) {
        return new Ledger(balance, entries.stream().filter(e -> e.season() >= firstSeasonKept).toList());
    }

    /**
     * @return the part of an annual sum that falls due in a week, so that a year's weeks add up to exactly the sum
     */
    public static long weeklyShare(long annual, int week) {
        return annual * week / WEEKS - annual * (week - 1) / WEEKS;
    }
}
