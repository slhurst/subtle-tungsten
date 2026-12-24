package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Team;

/**
 * @param winner         the winning team, or {@code null} if the scores finished level or the match was drawn
 * @param loser          the losing team, or {@code null} if the scores finished level or the match was drawn
 * @param margin         how the match was won, e.g. {@code "by 12 runs"}, {@code "by 3 wickets"} or
 *                       {@code "by an innings and 20 runs"}; empty for a draw. For a tie it's what
 *                       to call it if that isn't a match tied, as for a super over, and otherwise empty
 * @param drawn          whether time ran out before either side could win
 * @param noResult       whether rain ended a limited-overs match before there could be a result
 * @param ballsRemaining the legal balls the winner had still to face when it passed its target in a limited-overs
 *                       match, and otherwise 0
 */
public record MatchResult(Team winner, Team loser, int winnerRuns, int loserRuns, String margin, boolean drawn,
                          int ballsRemaining, boolean noResult) {

    /**
     * A result of any kind but no result.
     */
    public MatchResult(Team winner, Team loser, int winnerRuns, int loserRuns, String margin, boolean drawn,
                       int ballsRemaining) {
        this(winner, loser, winnerRuns, loserRuns, margin, drawn, ballsRemaining, false);
    }

    /**
     * @return the result of a limited-overs match that rain ended too soon for one
     */
    public static MatchResult noResult(int playerRuns, int opposingRuns) {
        return new MatchResult(null, null, playerRuns, opposingRuns, "", false, 0, true);
    }

    public MatchResult(Team winner, Team loser, int winnerRuns, int loserRuns, String margin, boolean drawn) {
        this(winner, loser, winnerRuns, loserRuns, margin, drawn, 0);
    }

    public MatchResult(Team winner, Team loser, int winnerRuns, int loserRuns, String margin) {
        this(winner, loser, winnerRuns, loserRuns, margin, false);
    }

    public boolean isTie() {
        return winner == null && !drawn && !noResult;
    }

    /**
     * @return the result in a line, e.g. {@code England won by 3 wickets (with 12 balls remaining)} or
     * {@code Match drawn}
     */
    public String summary() {
        if (noResult) {
            return "No result";
        }
        if (drawn) {
            return "Match drawn";
        }
        if (isTie()) {
            return margin.isEmpty() ? "Match tied" : margin;
        }
        String remaining = ballsRemaining == 0 ? ""
                : " (with " + ballsRemaining + (ballsRemaining == 1 ? " ball" : " balls") + " remaining)";
        return winner.name() + " won " + margin + remaining;
    }
}
