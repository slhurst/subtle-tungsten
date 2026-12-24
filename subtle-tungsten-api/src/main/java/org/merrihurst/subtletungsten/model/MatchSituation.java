package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

/**
 * Where a {@link Match} stands while it's being played: who leads, or what the side chasing still needs.
 */
final class MatchSituation {

    private MatchSituation() {
    }

    static String situation(Match match) {
        ImmutableList<Innings> inningses = match.inningses();
        if (inningses.isEmpty()) {
            return "";
        }
        Innings latest = match.getLatestInnings();
        Team lastBatting = latest.getBattingTeam();
        Team other = match.opponentOf(lastBatting);
        boolean inProgress = latest.getStatus() != InningsStatus.COMPLETE;
        if (inProgress && inningses.size() == match.totalInningses()) {
            return needs(match, lastBatting, other);
        }
        if (!inProgress && match.isFinalInningsNext()) {
            return needs(match, other, lastBatting);
        }
        boolean otherHasBatted = inningses.stream().anyMatch(i -> i.getBattingTeam().equals(other));
        if (inProgress && !otherHasBatted) {
            return "";
        }
        int difference = match.runsFor(lastBatting) - match.runsFor(other);
        if (difference == 0) {
            return "Scores are level";
        }
        Team leader = difference > 0 ? lastBatting : other;
        Team trailer = leader.equals(lastBatting) ? other : lastBatting;
        return leader.name() + " lead " + trailer.name() + " by " + Math.abs(difference);
    }

    static String requiredRunRate(Match match) {
        MatchType type = match.type();
        ImmutableList<Innings> inningses = match.inningses();
        if (inningses.isEmpty() || inningses.size() != match.totalInningses()) {
            return null;
        }
        Innings latest = match.getLatestInnings();
        if (latest.getStatus() == InningsStatus.COMPLETE) {
            return null;
        }
        Team chasing = latest.getBattingTeam();
        Team defending = match.opponentOf(chasing);
        int needed = runsNeeded(match, chasing, defending);
        // A Test's innings limit is Integer.MAX_VALUE, so this difference is only safe to multiply by the balls in an over once the
        // multi-day match's time left caps it below. Don't drop that min
        int inningsOversLeft = latest.getMaxOvers() - latest.getOvers().size();
        int oversLeft = type.isMultiDay() ? Math.min(inningsOversLeft, MatchClock.oversLeft(match)) : inningsOversLeft;
        // The over being bowled is part of the overs left, so the balls already bowled in it come off the total
        int partOverBalls = latest.getPartOver() == null ? 0 : latest.getPartOver().legalBalls();
        int ballsLeft = oversLeft * type.ballsPerOver() - partOverBalls;
        if (needed <= 0 || ballsLeft <= 0) {
            return null;
        }
        return Scorecard.formatRunsPerOver(needed, ballsLeft, type.ballsPerOver());
    }

    /**
     * @return the runs the chasing side must score to pass the defending side's total, which may be zero or less once it has
     */
    private static int runsNeeded(Match match, Team chasing, Team defending) {
        Innings latest = match.getLatestInnings();
        if (!match.type().isMultiDay() && latest.getStatus() == InningsStatus.COMPLETE && match.isFinalInningsNext()) {
            return match.target() - match.penaltiesOwedTo(chasing);
        }
        if (latest.getBattingTeam().equals(chasing) && latest.getStatus() != InningsStatus.COMPLETE
                && latest.getRunsToWin() != null) {
            return latest.getRunsToWin() - latest.getRuns();
        }
        return match.runsFor(defending) - match.runsFor(chasing) + 1;
    }

    private static String needs(Match match, Team chasing, Team defending) {
        int needed = runsNeeded(match, chasing, defending);
        if (needed <= 0) {
            // The runs it opens its innings with can be enough, and then the first ball ends it
            return chasing.name() + " have the runs they need already";
        }
        return chasing.name() + " need " + Match.plural(needed, "run") + " to win";
    }
}
