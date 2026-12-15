package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.Category;

import java.util.Objects;

/**
 * Money to be posted to a ledger, such as a transfer fee or cup prize money. The category says which way it goes.
 *
 * @param amount in pounds, never negative
 * @param note   what it's for, e.g. a player's name
 * @param side   whose side of the club it's for, since a club with a women's side keeps both sides' money in one
 *               ledger and it's still worth telling apart
 */
public record Cash(LedgerCategory category, long amount, String note, Category side) {
    public Cash {
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(side, "side");
        if (amount < 0) {
            throw new IllegalArgumentException("The category says which way money goes, not the sign of " + amount);
        }
    }

    /**
     * Money for the men's side, or for the club as a whole, which is what all money was before the women were paid.
     */
    public Cash(LedgerCategory category, long amount, String note) {
        this(category, amount, note, Category.MEN);
    }

    /**
     * @return the same money, for another side
     */
    public Cash forSide(Category newSide) {
        return new Cash(category, amount, note, newSide);
    }
}
