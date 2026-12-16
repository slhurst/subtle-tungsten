package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

/**
 * Words the batting side's score as it stood at a ball of one innings, for a moment played in 3D, where the
 * scoreboard is out of sight or, in a reel of highlights, shows only how the match ended. It's worked out from the
 * innings as it was then, not as it is now: a chase's target is the one the innings started with, and a lead is over
 * the innings before it.
 *
 * @param team        who was batting
 * @param runsToWin   the runs the innings needed to win the match, or {@code null} if it wasn't a chase
 * @param leadBefore  how far the batting side was ahead of the other before the innings began, negative if behind, or
 *                    {@code null} if the other side hadn't batted yet, when there's nothing to compare
 * @param ballsInIt   the legal balls the innings could last, or {@code null} if it's limited by time, not overs
 * @param ballsPerOver the legal balls in one of the format's overs
 */
record Scorelines(String team, Integer runsToWin, Integer leadBefore, Integer ballsInIt, int ballsPerOver) {

    /**
     * Call it while holding the innings' lock. The innings before it are only read for their totals, which no longer
     * change once a later innings has begun.
     *
     * @param inningsNumber which innings of the match, counting from 1
     */
    static Scorelines of(Match match, int inningsNumber) {
        Innings innings = match.inningses().get(inningsNumber - 1);
        Team batting = innings.getBattingTeam();
        boolean otherBatted = false;
        int difference = 0;
        for (Innings earlier : match.inningses().subList(0, inningsNumber - 1)) {
            boolean ours = earlier.getBattingTeam().equals(batting);
            difference += ours ? earlier.getRuns() : -earlier.getRuns();
            otherBatted |= !ours;
        }
        // A Test's innings has no limit but the match's time, which is told in days, not balls
        int overs = innings.getMaxOvers();
        Integer balls = match.type().isMultiDay() || overs > Integer.MAX_VALUE / match.type().ballsPerOver() ? null
                : overs * match.type().ballsPerOver();
        return new Scorelines(batting.name(), innings.getRunsToWin(), otherBatted ? difference : null, balls,
                match.type().ballsPerOver());
    }

    /**
     * @return the score before a ball and after it, the ball being the one that took the innings from the first
     * numbers to the second
     */
    MatchState.Scoreline either(int runsBefore, int wicketsBefore, int ballsBefore,
                                int runsAfter, int wicketsAfter, int ballsAfter) {
        return new MatchState.Scoreline(line(runsBefore, wicketsBefore, ballsBefore),
                line(runsAfter, wicketsAfter, ballsAfter));
    }

    /**
     * @param legalBalls the legal balls bowled in the innings so far
     * @return e.g. {@code "Kent 145/3 (17.2 ov), need 32 from 16 balls"}, or with {@code "lead by 40"} in an innings
     * that isn't a chase once the other side has batted
     */
    String line(int runs, int wickets, int legalBalls) {
        String score = team + " " + runs + "/" + wickets + " (" + Scorecard.formatOvers(legalBalls, ballsPerOver) + " ov)";
        String standing = standing(runs, legalBalls);
        return standing.isEmpty() ? score : score + ", " + standing;
    }

    private String standing(int runs, int legalBalls) {
        if (runsToWin != null) {
            int needed = runsToWin - runs;
            if (needed <= 0) {
                // The winning runs are the moment, which the picture has shown by now
                return "";
            }
            String need = "need " + count(needed, "run");
            int left = ballsInIt == null ? 0 : ballsInIt - legalBalls;
            return left > 0 ? need + " from " + count(left, "ball") : need;
        }
        if (leadBefore == null) {
            return "";
        }
        int lead = leadBefore + runs;
        if (lead == 0) {
            return "scores level";
        }
        return (lead > 0 ? "lead by " : "trail by ") + Math.abs(lead);
    }

    private static String count(int n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }
}
