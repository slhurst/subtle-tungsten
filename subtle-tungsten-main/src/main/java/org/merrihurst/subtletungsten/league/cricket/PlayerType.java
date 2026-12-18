package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.players.Player;

/**
 * What a player mainly is, which decides when they peak, how easily they break down and where selection looks for them.
 */
public enum PlayerType {
    BATTER, QUICK, MEDIUM_PACER, SPINNER;

    /**
     * A player is a bowler if they bowl better than they bat. A wicketkeeper never counts as one.
     */
    public static PlayerType of(Player player) {
        if (player.wicketkeeper()
                || player.battingAttributes().overallRating() >= player.bowlingAttributes().overallRating()) {
            return BATTER;
        }
        return switch (player.bowlingAttributes().style()) {
            case FAST, FAST_MEDIUM, MEDIUM_FAST -> QUICK;
            case MEDIUM -> MEDIUM_PACER;
            case FINGER_SPIN, WRIST_SPIN -> SPINNER;
        };
    }

    public boolean bowls() {
        return this != BATTER;
    }
}
