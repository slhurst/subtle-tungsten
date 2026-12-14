package org.merrihurst.subtletungsten.league;

import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

/**
 * Who won a match, and how to say so. The match's player team is taken to be neither home nor away, so the caller says
 * which is at home.
 */
record Verdict(Outcome outcome, String summary) {

    /**
     * Judges a match that's over, either because it's complete or because rain has ended it early. A limited-overs
     * match ended early is decided on run rate once its second innings has had as many overs as a delayed match would
     * have to leave it, and otherwise has no result.
     *
     * @param home the home side's team in the match
     */
    static Verdict of(Match match, Team home) {
        if (Scoring.ballsIn(match) == 0) {
            return new Verdict(Outcome.ABANDONED, "Match abandoned without a ball bowled");
        }
        if (match.isComplete()) {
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
        if (match.type().isMultiDay()) {
            return new Verdict(Outcome.DRAW, "Match drawn");
        }
        return onRunRate(match, home);
    }

    private static Verdict onRunRate(Match match, Team home) {
        if (match.inningses().size() < 2
                || Scoring.legalBalls(match.getLatestInnings()) < 6 * match.type().fewestOvers()) {
            return new Verdict(Outcome.NO_RESULT, "No result");
        }
        Innings first = match.inningses().getFirst();
        Innings second = match.getLatestInnings();
        // The score the side batting second needed to have beaten by now, to be ahead of the other's run rate
        int par = (int) ((long) first.getRuns() * Scoring.legalBalls(second) / Scoring.netRunRateBalls(first));
        if (second.getRuns() == par) {
            return new Verdict(Outcome.TIE, "Match tied on run rate");
        }
        Team winner = second.getRuns() > par ? second.getBattingTeam() : first.getBattingTeam();
        int margin = Math.abs(second.getRuns() - par);
        return new Verdict(winner.equals(home) ? Outcome.HOME_WIN : Outcome.AWAY_WIN,
                winner.name() + " won on run rate by " + margin + (margin == 1 ? " run" : " runs"));
    }
}
