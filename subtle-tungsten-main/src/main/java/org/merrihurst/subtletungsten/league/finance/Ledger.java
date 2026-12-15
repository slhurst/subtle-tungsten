package org.merrihurst.subtletungsten.league.finance;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A club's bank balance and the weekly entries that made it.
 *
 * @param balance in pounds, negative when overdrawn
 * @param entries oldest first; old seasons' may have been dropped (see {@link #compact})
 * @param history the totals of seasons whose entries have been {@link #archive archived}, oldest first
 */
public record Ledger(long balance, List<LedgerEntry> entries, List<SeasonSummary> history) {
    /**
     * The weeks in a financial year: the season's, then the off-season's.
     */
    public static final int WEEKS = 52;

    public Ledger {
        entries = List.copyOf(entries);
        history = history == null ? List.of() : List.copyOf(history);
    }

    public Ledger(long balance, List<LedgerEntry> entries) {
        this(balance, entries, List.of());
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
            added.add(new LedgerEntry(season, week, item.category(), signed, item.note(), item.side()));
            total += signed;
        }
        return new Ledger(total, added, history);
    }

    /**
     * @return the sum of a season's entries in a category, negative for a cost
     */
    public long total(int season, LedgerCategory category) {
        return entries.stream()
                .filter(e -> e.season() == season && e.category() == category)
                .mapToLong(LedgerEntry::amount)
                .sum()
                + history.stream().filter(s -> s.season() == season)
                .mapToLong(s -> s.totals().getOrDefault(category, 0L))
                .sum();
    }

    /**
     * Closing balances are worked back from today's, so they're only right for a ledger that has lost nothing to
     * {@link #compact}.
     *
     * @return every season anything is known of, oldest first, whether its entries are still held or not
     */
    public List<SeasonSummary> seasons() {
        Map<Integer, Map<LedgerCategory, Long>> totals = new TreeMap<>();
        history.forEach(s -> add(totals, s.season(), s.totals()));
        entries.forEach(e -> add(totals, e.season(), Map.of(e.category(), e.amount())));
        List<SeasonSummary> seasons = new ArrayList<>();
        long closing = balance;
        for (int season : new ArrayList<>(totals.keySet()).reversed()) {
            SeasonSummary summary = new SeasonSummary(season, totals.get(season), closing);
            seasons.add(summary);
            closing -= summary.change();
        }
        return seasons.reversed();
    }

    private static void add(Map<Integer, Map<LedgerCategory, Long>> totals, int season,
                            Map<LedgerCategory, Long> more) {
        Map<LedgerCategory, Long> held = totals.computeIfAbsent(season, _ -> new EnumMap<>(LedgerCategory.class));
        more.forEach((category, amount) -> held.merge(category, amount, Long::sum));
    }

    /**
     * Folds the lines of old seasons into a total for each, which keeps a long career's save small and its history
     * long. The balance stays as it is.
     */
    public Ledger archive(int firstSeasonKept) {
        List<SeasonSummary> archived = seasons().stream().filter(s -> s.season() < firstSeasonKept).toList();
        return new Ledger(balance, entries.stream().filter(e -> e.season() >= firstSeasonKept).toList(), archived);
    }

    /**
     * Drops the lines of old seasons and any history, for a ledger nobody reads. The balance stays as it is.
     */
    public Ledger compact(int firstSeasonKept) {
        return new Ledger(balance, entries.stream().filter(e -> e.season() >= firstSeasonKept).toList(), List.of());
    }

    /**
     * @return the part of an annual sum that falls due in a week, so that a year's weeks add up to exactly the sum
     */
    public static long weeklyShare(long annual, int week) {
        return annual * week / WEEKS - annual * (week - 1) / WEEKS;
    }
}
