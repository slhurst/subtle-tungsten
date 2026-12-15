package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Comparator;
import java.util.List;

/**
 * Who the computer's captain brings on for a concussed batter: the reserve most like them, as the playing conditions
 * ask a replacement to be, so a keeper for a keeper, a quick for a quick and a batter for a batter. It works from the
 * players alone, so draws no random numbers.
 */
public final class ConcussionReplacement {

    /**
     * A concussed player who bowls at least this well is replaced as a bowler, so one of their kind, pace or spin, is
     * looked for.
     */
    static final int BOWLER_RATING = 50;

    /**
     * How far apart in rating a replacement who doesn't do the concussed player's job counts as being. It's more than
     * any gap in ratings within a job, so a reserve who does the job always comes first.
     */
    static final int ANOTHER_JOB = 100;

    private ConcussionReplacement() {
    }

    /**
     * @param side     the side, with the concussed batter still in it
     * @param reserves who could come on, in the order the side's selectors would turn to them, which settles a tie
     * @return the reserve most like the concussed batter
     */
    public static Player likeForLike(Team side, Player concussed, List<Player> reserves) {
        boolean keeper = concussed.equals(side.wicketkeeper());
        return reserves.stream().min(Comparator.comparingInt(reserve -> unlikeness(concussed, keeper, reserve)))
                .orElseThrow(() -> new IllegalArgumentException("There's nobody to bring on"));
    }

    private static int unlikeness(Player concussed, boolean keeper, Player reserve) {
        int unlike = Math.abs(concussed.battingAttributes().overallRating()
                - reserve.battingAttributes().overallRating())
                + Math.abs(concussed.bowlingAttributes().overallRating() - reserve.bowlingAttributes().overallRating());
        if (keeper != reserve.wicketkeeper()) {
            unlike += ANOTHER_JOB;
        }
        if (concussed.bowlingAttributes().overallRating() >= BOWLER_RATING
                && concussed.bowlingAttributes().style().isSpin() != reserve.bowlingAttributes().style().isSpin()) {
            unlike += ANOTHER_JOB;
        }
        return unlike;
    }
}
