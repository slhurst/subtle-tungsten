package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * What the League pays at a season's end for what a club did in it: a merit payment for each place finished above
 * bottom (see {@link FinanceEngine#meritPayment}), and prizes for winning a division and for going up. The cup's prizes
 * are its rounds', which the two-sided layer's cup keeps.
 */
public final class PrizeMoney {

    private PrizeMoney() {
    }

    /**
     * @return the prize for winning a division
     */
    public static long champions(Division division) {
        return switch (division.level()) {
            case 1 -> 500_000;
            case 2 -> 150_000;
            case 3 -> 75_000;
            case 4 -> 50_000;
            default -> 20_000;
        };
    }

    /**
     * @return the prize for going up out of a division, which nobody can from the top one
     */
    public static long promotion(Division division) {
        return switch (division.level()) {
            case 1 -> 0;
            case 2 -> 100_000;
            case 3 -> 50_000;
            case 4 -> 30_000;
            default -> 15_000;
        };
    }

    /**
     * @param position where the club finished in its division, from 1
     * @param clubs    how many clubs are in the division
     * @param promoted whether it goes up, which finishing high enough doesn't ensure
     * @return what the club is paid at the season's end
     */
    public static List<Cash> season(Division division, int position, int clubs, boolean promoted) {
        return Stream.of(FinanceEngine.meritPayment(division, position, clubs),
                        new Cash(LedgerCategory.PRIZE, position == 1 ? champions(division) : 0, "Champions"),
                        new Cash(LedgerCategory.PRIZE, promoted ? promotion(division) : 0, "Promotion"))
                .filter(c -> c.amount() > 0)
                .toList();
    }

    public static String pounds(long amount) {
        return "£" + String.format(Locale.UK, "%,d", amount);
    }
}
