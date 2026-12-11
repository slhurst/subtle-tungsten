package org.merrihurst.subtletungsten.league.finance;

/**
 * One line of a ledger.
 *
 * @param amount in pounds, positive for money in and negative for money out
 */
public record LedgerEntry(int season, int week, LedgerCategory category, long amount, String note) {
}
