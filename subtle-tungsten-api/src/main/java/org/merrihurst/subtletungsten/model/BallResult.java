package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

/**
 * @param wicketType how the batter was out, or {@code null} if {@code wicket} is false
 * @param fielder    the fielder involved in the dismissal (catch, stumping or run out), or {@code null} if there wasn't one
 */
public record BallResult(int runs, boolean wicket, Player batter, WicketType wicketType, Player fielder) {

    public BallResult(int runs, boolean wicket, Player batter, WicketType wicketType) {
        this(runs, wicket, batter, wicketType, null);
    }

    public BallResult withFielder(Player fielder) {
        return new BallResult(runs, wicket, batter, wicketType, fielder);
    }
}
