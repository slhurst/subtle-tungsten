package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

/**
 * Whether a {@link Match} is over, and how it came out.
 */
final class MatchOutcome {

    private MatchOutcome() {
    }

    static boolean isComplete(Match match) {
        return isRainedOff(match) || isDecided(match) || isOutOfTime(match);
    }

    static MatchResult result(Match match) {
        MatchType type = match.type();
        ImmutableList<Innings> inningses = match.inningses();
        Team playerTeam = match.playerTeam();
        if (!isComplete(match)) {
            return null;
        }
        int playerRuns = match.runsFor(playerTeam);
        int opposingRuns = match.runsFor(match.opposingTeam());
        if (isRainedOff(match)) {
            return MatchResult.noResult(playerRuns, opposingRuns);
        }
        if (!isDecided(match)) {
            return new MatchResult(null, null, playerRuns, opposingRuns, "", true);
        }
        // How far the side batting last finished ahead of level: against its target if it had one, which rain may have
        // revised, and otherwise against the other side's total.
        Team lastBatting = match.getLatestInnings().getBattingTeam();
        Team other = match.opponentOf(lastBatting);
        Integer chaseTarget = inningses.size() == match.totalInningses() ? match.getLatestInnings().getRunsToWin() : null;
        int lead = chaseTarget == null ? match.runsFor(lastBatting) - match.runsFor(other)
                : match.getLatestInnings().getRuns() - (chaseTarget - 1);
        // Only rain gives a limited-overs chase a target other than one more than the first innings
        boolean revised = !type.isMultiDay() && chaseTarget != null && chaseTarget != match.runsFor(other) + 1;
        if (lead == 0) {
            return new MatchResult(null, null, playerRuns, opposingRuns, match.isSuperOver() ? "Super over tied" : "");
        }
        Team winner = lead > 0 ? lastBatting : other;
        Team loser = match.opponentOf(winner);
        int winnerRuns = match.runsFor(winner);
        int loserRuns = match.runsFor(loser);
        int difference = Math.abs(lead);

        String margin;
        int ballsRemaining = 0;
        if (match.isSuperOver()) {
            // Only who won it matters, so nobody counts by how much
            margin = "the super over";
        } else if (inningses.size() < match.totalInningses()) {
            margin = "by an innings and " + Match.plural(difference, "run");
        } else if (match.getLatestInnings().getBattingTeam().equals(winner)) {
            // The side batting last won by passing the target, so count the wickets it had left
            int wicketsInHand = winner.players().size() - 1 - match.getLatestInnings().getWickets();
            margin = "by " + Match.plural(wicketsInHand, "wicket");
            if (!type.isMultiDay()) {
                ballsRemaining = ballsLeftIn(match.getLatestInnings());
            }
        } else {
            margin = "by " + Match.plural(difference, "run");
        }
        if (revised) {
            margin += " (DLS method)";
        }
        return new MatchResult(winner, loser, winnerRuns, loserRuns, margin, false, ballsRemaining);
    }

    /**
     * @return the legal balls an innings could still have had, of the overs it was allowed
     */
    private static int ballsLeftIn(Innings innings) {
        int bowled = innings.getOvers().stream().mapToInt(Over::legalBalls).sum()
                + (innings.getPartOver() == null ? 0 : innings.getPartOver().legalBalls());
        return Math.max(0, innings.getMaxOvers() * innings.getMatchType().ballsPerOver()
                - bowled);
    }

    /**
     * Whether the match has been won or tied, rather than drawn: every innings has been played to its end, or the
     * final innings isn't needed.
     */
    static boolean isDecided(Match match) {
        if (isInningsVictory(match)) {
            return true;
        }
        if (match.inningses().size() < match.totalInningses()) {
            return false;
        }
        Innings last = match.getLatestInnings();
        if (last.getStatus() != InningsStatus.COMPLETE) {
            return false;
        }
        // The final innings can also end because time ran out, which only decides the match if the chase was finished
        Team chasing = last.getBattingTeam();
        Team defending = match.opponentOf(chasing);
        return !match.type().isMultiDay() || last.isAllOut() || match.runsFor(chasing) > match.runsFor(defending);
    }

    /**
     * @return whether rain has ended a limited-overs match without a result: the second side can't have the fewest
     * overs that make one, and it wasn't bowled out or past its target first
     */
    private static boolean isRainedOff(Match match) {
        MatchType type = match.type();
        if (type.isMultiDay() || RainAllotment.of(match).second() >= type.fewestOvers()) {
            return false;
        }
        Innings latest = match.getLatestInnings();
        if (latest == null) {
            return true;
        }
        if (latest.getStatus() != InningsStatus.COMPLETE) {
            return false;
        }
        boolean chaseSettled = match.inningses().size() == match.totalInningses() && (latest.isAllOut()
                || latest.getRunsToWin() != null && latest.getRuns() >= latest.getRunsToWin());
        return !chaseSettled;
    }

    private static boolean isOutOfTime(Match match) {
        return match.type().isMultiDay() && MatchClock.oversLeft(match) == 0;
    }

    private static boolean isInningsVictory(Match match) {
        // An innings that ended because time ran out doesn't count: the side wasn't beaten. One it declared does
        Innings latest = match.getLatestInnings();
        if (!match.isFinalInningsNext() || latest.getStatus() != InningsStatus.COMPLETE
                || !(latest.isAllOut() || latest.isDeclared())) {
            return false;
        }
        // The team still to bat has batted once fewer than the other, which has finished
        Team yetToBat = match.opponentOf(match.inningses().getLast().getBattingTeam());
        Team finished = match.opponentOf(yetToBat);
        return match.runsFor(finished) < match.runsFor(yetToBat);
    }
}
