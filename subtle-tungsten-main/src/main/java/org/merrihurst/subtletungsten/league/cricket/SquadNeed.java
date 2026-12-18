package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.league.SquadPlace;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;

/**
 * What a club goes shopping for. It's coarser than {@link Role}: an all-rounder fills whichever place they're nearer to,
 * so that a roster isn't thought short of bowlers for having ones who bat as well. Its rule is the one the computer's
 * market has always shopped by, so that telling all-rounders apart changes no signings.
 */
public enum SquadNeed implements SquadPlace {
    KEEPER(2), BATTER(6), PACE(5), SPIN(2);

    /** How far a player's bowling may trail their batting and still be thought of as a bowler. */
    private static final int ALL_ROUNDER_MARGIN = 5;

    private final int wanted;

    SquadNeed(int wanted) {
        this.wanted = wanted;
    }

    private static final List<SquadNeed> ALL = List.of(values());

    @Override
    public int wanted() {
        return wanted;
    }

    @Override
    public List<SquadNeed> places() {
        return ALL;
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
