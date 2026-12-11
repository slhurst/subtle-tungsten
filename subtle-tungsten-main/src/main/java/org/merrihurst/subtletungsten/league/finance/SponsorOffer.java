package org.merrihurst.subtletungsten.league.finance;

/**
 * What a sponsor offers for a slot.
 *
 * @param seasons        how long the deal lasts
 * @param promotionBonus paid if the club goes up
 * @param trophyBonus    paid for a trophy
 * @param relegationCut  the percentage taken off the fee if the club goes down
 * @param releaseClause  whether the sponsor may walk away if the club goes down, which it then does
 */
public record SponsorOffer(SponsorSlot slot, String sponsor, int seasons, long annualFee, long promotionBonus,
                           long trophyBonus, int relegationCut, boolean releaseClause) {
}
