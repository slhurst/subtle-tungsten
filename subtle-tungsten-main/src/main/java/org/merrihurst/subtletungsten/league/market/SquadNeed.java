package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.players.Player;

/**
 * What a club goes shopping for. It's coarser than {@link Role}: an all-rounder fills whichever place they're nearer to,
 * so that a roster isn't thought short of bowlers for having ones who bat as well. Its rule is the one the computer's
 * market has always shopped by, so that telling all-rounders apart changes no signings.
 */
enum SquadNeed {
    KEEPER(2), BATTER(6), PACE(5), SPIN(2);

    /** How far a player's bowling may trail their batting and still be thought of as a bowler. */
    private static final int ALL_ROUNDER_MARGIN = 5;

    private final int wanted;

    SquadNeed(int wanted) {
        this.wanted = wanted;
    }

    /**
     * @return how many of these a balanced roster has
     */
    int wanted() {
        return wanted;
    }

    static SquadNeed of(Player player) {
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
