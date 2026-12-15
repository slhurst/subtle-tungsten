package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.Category;

/**
 * One line of a ledger.
 *
 * @param amount in pounds, positive for money in and negative for money out
 * @param side   whose side of the club it was for; the club's own costs, such as its staff and its ground, are the
 *               men's, and a line saved before the sides were told apart is too
 */
public record LedgerEntry(int season, int week, LedgerCategory category, long amount, String note, Category side) {
    public LedgerEntry {
        side = side == null ? Category.MEN : side;
    }

    public LedgerEntry(int season, int week, LedgerCategory category, long amount, String note) {
        this(season, week, category, amount, note, Category.MEN);
    }
}
