package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * What the League pays at a season's end for what a club did in it: a merit payment for each place finished above
 * bottom (see {@link FinanceEngine#meritPayment}), and prizes for winning a division and for going up. The cup's prizes
 * are its rounds' ({@link org.merrihurst.subtletungsten.league.competition.CupRound}).
 */
public final class PrizeMoney {

    private PrizeMoney() {
    }

    /**
     * @return the prize for winning a division
     */
    public static long champions(Division division) {
        return switch (division) {
            case ONE -> 500_000;
            case TWO -> 150_000;
            case THREE -> 75_000;
            case FOUR -> 50_000;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 20_000;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> champions(division.standing());
        };
    }

    /**
     * @return the prize for going up out of a division, which nobody can from the top one
     */
    public static long promotion(Division division) {
        return switch (division) {
            case ONE -> 0;
            case TWO -> 100_000;
            case THREE -> 50_000;
            case FOUR -> 30_000;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 15_000;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> promotion(division.standing());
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
