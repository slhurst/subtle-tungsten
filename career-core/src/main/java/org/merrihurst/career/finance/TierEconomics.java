package org.merrihurst.career.finance;

import org.merrihurst.career.model.Division;

/**
 * The sums that depend on how high a club plays, all in one place so that the economy can be tuned. Annual amounts
 * are for one club.
 *
 * @param crowdFactor     how much of a club's support turns out at this level
 * @param ticketPrice     the going rate for a day of the yardstick format, in cricket a limited-overs match
 * @param centralMoney    the share of the League's broadcasting deal
 * @param meritStep       the merit payment for each place finished above bottom
 * @param averageWage     the starting point for a player's wage
 * @param trip            the cost of taking a side to a day of an event it doesn't host
 * @param cateringPerHead what a spectator spends on food and drink at a one-day match, after its cost (see
 *                        {@link Concessions})
 * @param merchandisePerHead what a spectator of a club of typical popularity spends on programmes and in the club
 *                        shop at a one-day match, after their cost
 * @param boxSeatPrice    what a place in a hospitality box fetches for a day
 * @param shirtSponsor    the fee a middling club's main shirt sponsor pays
 * @param overdraft       how far into the red a club can go and still pay its wages
 * @param creditLimit     the most a club can owe in building loans
 */
public record TierEconomics(double crowdFactor, long ticketPrice, long centralMoney, long meritStep, long averageWage,
                            long trip, double cateringPerHead, double merchandisePerHead, long boxSeatPrice,
                            long shirtSponsor, long overdraft, long creditLimit) {

    // Division One's central money is above the County Championship's on purpose. The County Championship's clubs earn
    // far more from gates, sponsors, boxes and merit payments, so they stay well ahead (EconomyReport's money gap
    // checks it), while Division One's smaller crowds needed the extra central money for its clubs to stay viable when
    // it was tuned. Central money was cut when concessions were added and crowds made to follow popularity more
    // steeply, so that more of a club's money follows its crowds (see docs/league.md, "Matchday concessions").
    //
    // Sponsors and concessions were cut in the top three divisions when the owners stopped taking dividends from the
    // computer clubs, so that a typical club earns less than it can spend and a rich one's balance levels off, as it
    // would grow for ever otherwise (see docs/league.md, "Where the money goes"). Sponsors were cut most, as they pay
    // the square of a club's popularity and so are most of what the richest clubs have to spare. Division Two now takes
    // what Division Three does from both, rather than less, as a cut below a lower division's would make no sense.
    private static final TierEconomics ONE = new TierEconomics(1, 25, 600_000, 100_000, 400_000,
            12_000, 4.5, 1.8, 90, 360_000, 2_500_000, 10_000_000);
    private static final TierEconomics TWO = new TierEconomics(0.65, 20, 1_100_000, 20_000, 150_000,
            7_000, 3, 1.125, 53, 120_000, 1_000_000, 4_000_000);
    private static final TierEconomics THREE = new TierEconomics(0.45, 15, 920_000, 8_000, 70_000,
            4_000, 2.5, 0.8, 40, 60_000, 400_000, 1_500_000);
    private static final TierEconomics FOUR = new TierEconomics(0.3, 12, 820_000, 4_000, 40_000,
            3_000, 2.5, 0.8, 40, 60_000, 250_000, 1_200_000);
    private static final TierEconomics NATIONAL = new TierEconomics(0.15, 9, 200_000, 1_000, 8_000,
            800, 1.5, 0.4, 25, 15_000, 100_000, 350_000);

    public static TierEconomics of(Division division) {
        return switch (division.level()) {
            case 1 -> ONE;
            case 2 -> TWO;
            case 3 -> THREE;
            case 4 -> FOUR;
            default -> NATIONAL;
        };
    }
}
