package org.merrihurst.subtletungsten.league.competition;

/**
 * One club's row in a league table.
 *
 * @param position   from 1 at the top
 * @param noResult   matches with no result, including those abandoned without a ball bowled
 * @param points     after any deduction
 * @param deducted   the points taken off
 * @param netRunRate across the limited-overs matches with a result, or {@code null} if there aren't any
 */
public record Standing(int position, int clubId, int played, int won, int lost, int tied, int drawn, int noResult,
                       int fourDayWins, int points, int deducted, Double netRunRate) {
}
