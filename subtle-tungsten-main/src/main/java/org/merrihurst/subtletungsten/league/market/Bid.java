package org.merrihurst.subtletungsten.league.market;

/**
 * One club's offer of a fee for another's player.
 */
public record Bid(int buyerClubId, int playerId, long fee) {
}
