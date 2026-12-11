package org.merrihurst.subtletungsten.league.finance;

import java.util.Objects;

/**
 * Money to be posted to a ledger, such as a transfer fee or cup prize money. The category says which way it goes.
 *
 * @param amount in pounds, never negative
 * @param note   what it's for, e.g. a player's name
 */
public record Cash(LedgerCategory category, long amount, String note) {
    public Cash {
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(note, "note");
        if (amount < 0) {
            throw new IllegalArgumentException("The category says which way money goes, not the sign of " + amount);
        }
    }
}
