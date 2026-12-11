package org.merrihurst.subtletungsten.league.market;

/**
 * A player lent by the club holding their contract. Every loan ends with its season at the latest.
 *
 * @param fromWeek   the week it was made, 0 for the off-season
 * @param untilWeek  the last week it covers
 * @param wageShare  the percentage of the player's wage that the borrower pays
 * @param fee        what the borrower pays up front
 * @param recallable whether the parent club may end it early
 */
public record PlayerLoan(int playerId, int parentClubId, int borrowingClubId, int fromWeek, int untilWeek,
                         int wageShare, long fee, boolean recallable) {
    public PlayerLoan {
        if (parentClubId == borrowingClubId) {
            throw new IllegalArgumentException("A club can't lend to itself: " + parentClubId);
        }
        if (wageShare < 0 || wageShare > 100 || fee < 0) {
            throw new IllegalArgumentException("A loan can't have a wage share of " + wageShare + " and a fee of " + fee);
        }
        if (untilWeek < fromWeek || untilWeek > MarketRules.SEASON_WEEKS) {
            throw new IllegalArgumentException("A loan can't run from week " + fromWeek + " to " + untilWeek);
        }
    }
}
