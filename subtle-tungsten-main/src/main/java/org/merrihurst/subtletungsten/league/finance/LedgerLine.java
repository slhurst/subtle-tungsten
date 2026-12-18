package org.merrihurst.subtletungsten.league.finance;

import java.util.Comparator;

/**
 * What an entry in a club's ledger is for. The career's own lines are {@link LedgerCategory}'s; a sport, or a layer
 * such as the two-sided one, brings lines of its own for money only it has, such as a car's development, by
 * implementing this too. A line's name is what a save keeps, so it must be unique among every line a career knows.
 */
public interface LedgerLine {

    /**
     * Lines in the order a club's accounts list them: by {@link #place}, then by name for lines that share one.
     */
    Comparator<LedgerLine> ORDER = Comparator.comparingInt(LedgerLine::place).thenComparing(LedgerLine::name);

    /**
     * @return the line's name, as a save keeps it
     */
    String name();

    /**
     * @return whether it's money in
     */
    boolean income();

    /**
     * @return whether it counts towards a profit or loss, which money that's only moved about, such as borrowing,
     * doesn't
     */
    default boolean earnings() {
        return true;
    }

    /**
     * @return where the line is listed among a club's accounts, lowest first; the career's own lines are spaced ten
     * apart so that another's can go between them
     */
    int place();
}
