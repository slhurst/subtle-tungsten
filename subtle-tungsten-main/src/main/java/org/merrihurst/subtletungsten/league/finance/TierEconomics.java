package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;

/**
 * The sums that depend on how high a club plays, all in one place so that the economy can be tuned. Annual amounts
 * are for one club.
 *
 * @param crowdFactor     how much of a club's support turns out at this level
 * @param ticketPrice     the going rate for a day's limited-overs cricket
 * @param centralMoney    the share of the League's broadcasting deal
 * @param meritStep       the merit payment for each place finished above bottom
 * @param averageWage     the starting point for a player's wage
 * @param awayTrip        the cost of taking a side away for a day's match
 * @param cateringPerHead what a spectator spends on food and drink, after its cost
 * @param boxSeatPrice    what a place in a hospitality box fetches for a day
 * @param shirtSponsor    the fee a middling club's main shirt sponsor pays
 * @param overdraft       how far into the red a club can go and still pay its wages
 * @param creditLimit     the most a club can owe in building loans
 */
public record TierEconomics(double crowdFactor, long ticketPrice, long centralMoney, long meritStep, long averageWage,
                            long awayTrip, long cateringPerHead, long boxSeatPrice, long shirtSponsor, long overdraft,
                            long creditLimit) {

    // Division One's central money is above the County Championship's on purpose. The County Championship's clubs earn
    // far more from gates, sponsors, boxes and merit payments, so they stay well ahead (EconomyReport's money gap
    // checks it), while Division One's smaller crowds needed the extra central money for its clubs to stay viable when
    // it was tuned.
    private static final TierEconomics ONE = new TierEconomics(1, 25, 1_400_000, 100_000, 400_000,
            12_000, 2, 100, 600_000, 2_500_000, 10_000_000);
    private static final TierEconomics TWO = new TierEconomics(0.65, 20, 1_700_000, 20_000, 150_000,
            7_000, 2, 70, 200_000, 1_000_000, 4_000_000);
    private static final TierEconomics THREE = new TierEconomics(0.45, 15, 1_000_000, 8_000, 70_000,
            4_000, 2, 50, 80_000, 400_000, 1_500_000);
    private static final TierEconomics FOUR = new TierEconomics(0.3, 12, 850_000, 4_000, 40_000,
            3_000, 2, 40, 60_000, 250_000, 1_200_000);
    private static final TierEconomics NATIONAL = new TierEconomics(0.15, 9, 200_000, 1_000, 8_000,
            800, 2, 25, 15_000, 100_000, 350_000);

    public static TierEconomics of(Division division) {
        return switch (division) {
            case ONE -> ONE;
            case TWO -> TWO;
            case THREE -> THREE;
            case FOUR -> FOUR;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> NATIONAL;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> of(division.standing());
        };
    }
}
