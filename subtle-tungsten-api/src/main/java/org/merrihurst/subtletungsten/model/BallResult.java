package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

/**
 * @param wicketType how the batter was out, or {@code null} if {@code wicket} is false
 */
public record BallResult(int runs, boolean wicket, Player batter, WicketType wicketType) {
}
