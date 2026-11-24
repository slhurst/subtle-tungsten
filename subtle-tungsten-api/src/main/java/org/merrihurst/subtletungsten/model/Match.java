package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

public record Match(long id, ImmutableList<Innings> inningses, Team playerTeam, Team opposingTeam, MatchType type) {

    public Innings getLatestInnings() {
        return inningses.isEmpty() ? null : inningses.getLast();
    }

    public Match withInnings(Innings innings) {
        ImmutableList<Innings> newInningses = ImmutableList.<Innings>builder()
                .addAll(inningses)
                .add(innings)
                .build();
        return new Match(id, newInningses, playerTeam, opposingTeam, type);
    }

    /**
     * A match is over once every innings has been played, or when the side that has batted fewer times is still
     * ahead after the other side has finished batting (an innings victory), so it need not bat again.
     */
    public boolean isComplete() { //TODO: follow-ons
        return inningses.size() >= totalInningses() || isInningsVictory();
    }

    /**
     * @return the result, or {@code null} while the match is still in progress
     */
    public MatchResult result() {
        if (!isComplete()) {
            return null;
        }
        int playerRuns = runsFor(playerTeam);
        int opposingRuns = runsFor(opposingTeam);
        if (playerRuns == opposingRuns) {
            return new MatchResult(null, null, playerRuns, opposingRuns, "");
        }
        Team winner = playerRuns > opposingRuns ? playerTeam : opposingTeam;
        Team loser = winner.equals(playerTeam) ? opposingTeam : playerTeam;
        int winnerRuns = Math.max(playerRuns, opposingRuns);
        int loserRuns = Math.min(playerRuns, opposingRuns);
        int difference = winnerRuns - loserRuns;

        String margin;
        if (inningses.size() < totalInningses()) {
            margin = "by an innings and " + plural(difference, "run");
        } else if (getLatestInnings().getBattingTeam().equals(winner)) {
            // The side batting last won by passing the target, so count the wickets it had left
            int wicketsInHand = winner.players().size() - 1 - getLatestInnings().getWickets();
            margin = "by " + plural(wicketsInHand, "wicket");
        } else {
            margin = "by " + plural(difference, "run");
        }
        return new MatchResult(winner, loser, winnerRuns, loserRuns, margin);
    }

    /**
     * Describes where the match stands, whether an innings is in progress or has just finished: what the side
     * chasing needs to win, or who leads by how much.
     *
     * @return the summary, or an empty string if there's nothing meaningful to say yet
     */
    public String situation() {
        if (inningses.isEmpty()) {
            return "";
        }
        Innings latest = getLatestInnings();
        Team lastBatting = latest.getBattingTeam();
        Team other = lastBatting.equals(playerTeam) ? opposingTeam : playerTeam;
        boolean inProgress = latest.getStatus() != InningsStatus.COMPLETE;
        if (inProgress && inningses.size() == totalInningses()) {
            return needs(lastBatting, other);
        }
        if (!inProgress && isFinalInningsNext()) {
            return needs(other, lastBatting);
        }
        boolean otherHasBatted = inningses.stream().anyMatch(i -> i.getBattingTeam().equals(other));
        if (inProgress && !otherHasBatted) {
            return "";
        }
        int difference = runsFor(lastBatting) - runsFor(other);
        if (difference == 0) {
            return "Scores are level";
        }
        Team leader = difference > 0 ? lastBatting : other;
        Team trailer = leader.equals(lastBatting) ? other : lastBatting;
        return leader.name() + " lead " + trailer.name() + " by " + Math.abs(difference);
    }

    private String needs(Team chasing, Team defending) {
        int needed = runsFor(defending) - runsFor(chasing) + 1;
        return chasing.name() + " need " + plural(needed, "run") + " to win";
    }

    /**
     * @return the total runs scored by the team across all its innings so far
     */
    public int runsFor(Team team) {
        return inningses.stream().filter(i -> i.getBattingTeam().equals(team)).mapToInt(Innings::getRuns).sum();
    }

    /**
     * @return whether the next innings is the last one in the match
     */
    public boolean isFinalInningsNext() {
        return inningses.size() == totalInningses() - 1;
    }

    private int totalInningses() {
        return type.getMaxInningsesPerTeam() * 2;
    }

    private boolean isInningsVictory() {
        if (!isFinalInningsNext()) {
            return false;
        }
        // The team still to bat has batted once fewer than the other, which has finished
        Team yetToBat = inningses.getLast().getBattingTeam().equals(playerTeam) ? opposingTeam : playerTeam;
        Team finished = yetToBat.equals(playerTeam) ? opposingTeam : playerTeam;
        return runsFor(finished) < runsFor(yetToBat);
    }

    private static String plural(int count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }
}
