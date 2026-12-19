package org.merrihurst.career.finance;

/**
 * A player a club could be made to sell.
 *
 * @param value what they'd fetch, in pounds
 */
public record SquadAsset(int playerId, long value) {
}
