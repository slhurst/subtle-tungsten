package org.merrihurst.subtletungsten.model.players;

/**
 * How a batter has been told to play. Attacking scores more, especially in boundaries, but risks more wickets;
 * defending the opposite. How much it helps or costs depends on the batter's aggressive or defensive ability.
 */
public enum BattingAggression {
    ATTACK,
    NEUTRAL,
    DEFEND
}
