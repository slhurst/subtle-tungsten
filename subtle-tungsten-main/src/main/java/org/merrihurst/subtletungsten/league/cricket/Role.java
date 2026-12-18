package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.players.Player;

/**
 * The part a player plays, as the user sees and searches for it. It's worked out from the player's ratings, so it
 * changes as they develop and nothing of it is saved.
 *
 * <p>All-rounders are told apart by how near the weaker of their two ratings comes to the stronger. It's a proportion
 * rather than a number of points, so that it means the same in a village side as in the first division. A role says
 * how a player's ratings balance, not how good either is.
 */
public enum Role {
    KEEPER, BATTER, BATTING_ALL_ROUNDER, TRUE_ALL_ROUNDER, BOWLING_ALL_ROUNDER, PACE, SPIN;

    /** The share of the stronger rating the weaker needs for a player to be equally either. */
    static final double TRUE_ALL_ROUNDER_SHARE = 0.9;
    /** The share of the stronger rating the weaker needs for a player to be an all-rounder at all. */
    static final double ALL_ROUNDER_SHARE = 0.7;

    public static Role of(Player player) {
        if (player.wicketkeeper()) {
            return KEEPER;
        }
        int batting = player.battingAttributes().overallRating();
        int bowling = player.bowlingAttributes().overallRating();
        double share = (double) Math.min(batting, bowling) / Math.max(1, Math.max(batting, bowling));
        if (share >= TRUE_ALL_ROUNDER_SHARE) {
            return TRUE_ALL_ROUNDER;
        }
        if (share >= ALL_ROUNDER_SHARE) {
            return batting > bowling ? BATTING_ALL_ROUNDER : BOWLING_ALL_ROUNDER;
        }
        if (batting > bowling) {
            return BATTER;
        }
        return player.bowlingAttributes().style().isSpin() ? SPIN : PACE;
    }
}
