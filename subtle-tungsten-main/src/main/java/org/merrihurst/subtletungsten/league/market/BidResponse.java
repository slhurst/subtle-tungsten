package org.merrihurst.subtletungsten.league.market;

/**
 * A selling or lending club's answer.
 *
 * @param fee    what it would accept: the counter-offer, or the bid itself if accepted, or 0 if rejected
 * @param reason why, for showing to the user
 */
public record BidResponse(Verdict verdict, long fee, String reason) {
}
