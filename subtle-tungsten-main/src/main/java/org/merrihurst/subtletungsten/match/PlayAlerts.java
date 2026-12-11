package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

/**
 * More moments the user may want play to stop for when it's playing on by itself: a change of bowler, and an expensive
 * over. Like {@link Milestones}, they only decide when play pauses, and the page chooses which of them to stop for.
 */
final class PlayAlerts {

    private PlayAlerts() {
    }

    /**
     * The fewest runs that make an over expensive. Each is about twice a normal scoring rate for the format, rounded
     * up, so it marks an over that's gone for plenty rather than an ordinary one with a boundary in it. A T20 over goes
     * for 7 or 8 as a matter of course, a one-day over for 5 or 6 and a Test over for about 3, where 10 is already a
     * costly over.
     */
    static int expensiveOverRuns(MatchType type) {
        return switch (type) {
            case TEST, FOUR_DAY -> 10;
            case FIFTY_OVER -> 12;
            case TWENTY_OVER -> 15;
        };
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @param nextBowler who will bowl the next over, or {@code null} if that isn't known
     * @return e.g. {@code "Bowling change: JM Anderson replaces SCJ Broad"} if someone other than whoever bowled the last
     * over from that end will bowl the next, or {@code null} if it's the same bowler, an over is in progress, or no over
     * has yet been bowled from that end
     */
    static String bowlingChange(Innings innings, Player nextBowler) {
        Player lastFromThisEnd = innings.bowlerTwoOversAgo();
        if (innings.getPartOver() != null || nextBowler == null || lastFromThisEnd == null
                || nextBowler.equals(lastFromThisEnd)) {
            return null;
        }
        return "Bowling change: " + nextBowler.name() + " replaces " + lastFromThisEnd.name();
    }

    /**
     * Call it while holding the innings' lock.
     *
     * @return e.g. {@code "18 off the over"} if the over just finished was {@linkplain #expensiveOverRuns expensive},
     * otherwise {@code null}, as it is while an over is in progress
     */
    static String expensiveOver(Innings innings) {
        if (innings.getPartOver() != null || innings.getOvers().isEmpty()) {
            return null;
        }
        int runs = innings.getOvers().getLast().ballResults().stream().mapToInt(BallResult::runs).sum();
        return runs >= expensiveOverRuns(innings.getMatchType()) ? runs + " off the over" : null;
    }
}
