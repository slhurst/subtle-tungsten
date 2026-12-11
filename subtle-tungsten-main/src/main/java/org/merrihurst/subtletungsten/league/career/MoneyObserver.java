package org.merrihurst.subtletungsten.league.career;

/**
 * Something told each week's money while its ledgers still hold the week's entries, which a computer club's ledger
 * doesn't keep once the week is over.
 */
@FunctionalInterface
public interface MoneyObserver {

    /**
     * Sees nothing, which is what a career normally does.
     */
    MoneyObserver NONE = (_, _, _) -> {
    };

    /**
     * @param season the season the week belongs to
     * @param week   the week just settled; the entries a ledger holds are this week's, and the off-season's just before
     *               the first week
     */
    void weekSettled(int season, int week, Money money);
}
