package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.versus.Outcome;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.players.Team;

/**
 * Who won a match, and how to say so. The match's player team is taken to be neither home nor away, so the caller says
 * which is at home.
 */
record Verdict(Outcome outcome, String summary) {

    /**
     * Judges a match that's complete.
     *
     * @param home the home side's team in the match
     */
    static Verdict of(Match match, Team home) {
        if (Scoring.ballsIn(match) == 0) {
            return new Verdict(Outcome.ABANDONED, "Match abandoned without a ball bowled");
        }
        MatchResult result = match.result();
        if (result.noResult()) {
            return new Verdict(Outcome.NO_RESULT, "No result");
        }
        if (result.drawn()) {
            return new Verdict(Outcome.DRAW, result.summary());
        }
        if (result.isTie()) {
            return new Verdict(Outcome.TIE, result.summary());
        }
        return new Verdict(result.winner().equals(home) ? Outcome.HOME_WIN : Outcome.AWAY_WIN, result.summary());
    }
}
