package org.merrihurst.subtletungsten.league.market;

/**
 * A piece of completed business, for the ledger and the news.
 *
 * @param fromClubId the club the player left, or 0 if they had none
 * @param toClubId   the club they went to, or 0 if they were let go
 * @param fee        what {@code toClubId} pays {@code fromClubId}, or for a release the severance {@code fromClubId}
 *                   pays the player
 * @param annualWage the player's wage under their contract afterwards
 */
public record Deal(DealType type, int playerId, int fromClubId, int toClubId, long fee, long annualWage) {
}
