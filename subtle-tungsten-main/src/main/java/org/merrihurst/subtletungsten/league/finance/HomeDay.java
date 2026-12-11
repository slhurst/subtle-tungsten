package org.merrihurst.subtletungsten.league.finance;

/**
 * A day of cricket at a club's ground.
 *
 * @param crowd       how many came
 * @param ticketPrice in pounds
 * @param cup         whether it was a cup tie, whose gate is split and so is posted as {@link LedgerCategory#CUP_GATE}
 */
public record HomeDay(int crowd, long ticketPrice, boolean cup) {
}
