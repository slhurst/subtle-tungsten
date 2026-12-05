package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Team;

/**
 * @param winner the winning team, or {@code null} if the scores finished level or the match was drawn
 * @param loser  the losing team, or {@code null} if the scores finished level or the match was drawn
 * @param margin how the match was won, e.g. {@code "by 12 runs"}, {@code "by 3 wickets"} or {@code "by an innings and 20 runs"};
 *               empty for a tie or a draw
 * @param drawn  whether time ran out before either side could win
 */
public record MatchResult(Team winner, Team loser, int winnerRuns, int loserRuns, String margin, boolean drawn) {

    public MatchResult(Team winner, Team loser, int winnerRuns, int loserRuns, String margin) {
        this(winner, loser, winnerRuns, loserRuns, margin, false);
    }

    public boolean isTie() {
        return winner == null && !drawn;
    }

    /**
     * @return the result in a line, e.g. {@code England won by 3 wickets} or {@code Match drawn}
     */
    public String summary() {
        if (drawn) {
            return "Match drawn";
        }
        return isTie() ? "Match tied" : winner.name() + " won " + margin;
    }
}
