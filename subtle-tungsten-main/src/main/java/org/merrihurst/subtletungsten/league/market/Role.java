package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.players.Player;

/**
 * The part a player mainly plays, which is what a club is short of when it goes shopping.
 */
public enum Role {
    KEEPER(2), BATTER(6), PACE(5), SPIN(2);

    /** How far a player's bowling may trail their batting and still be thought of as a bowler. */
    private static final int ALL_ROUNDER_MARGIN = 5;

    private final int wanted;

    Role(int wanted) {
        this.wanted = wanted;
    }

    /**
     * @return how many of these a balanced roster has
     */
    public int wanted() {
        return wanted;
    }

    public static Role of(Player player) {
        if (player.wicketkeeper()) {
            return KEEPER;
        }
        if (player.bowlingAttributes().overallRating()
                < player.battingAttributes().overallRating() - ALL_ROUNDER_MARGIN) {
            return BATTER;
        }
        return player.bowlingAttributes().style().isSpin() ? SPIN : PACE;
    }
}
