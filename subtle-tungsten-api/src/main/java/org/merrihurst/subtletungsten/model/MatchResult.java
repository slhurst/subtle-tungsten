package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Team;

/**
 * @param winner the winning team, or {@code null} if the scores finished level
 * @param loser  the losing team, or {@code null} if the scores finished level
 * @param margin how the match was won, e.g. {@code "by 12 runs"}, {@code "by 3 wickets"} or {@code "by an innings and 20 runs"};
 *               empty for a tie
 */
public record MatchResult(Team winner, Team loser, int winnerRuns, int loserRuns, String margin) {

    public boolean isTie() {
        return winner == null;
    }
}
