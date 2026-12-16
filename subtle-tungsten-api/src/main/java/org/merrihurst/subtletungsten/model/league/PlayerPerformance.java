package org.merrihurst.subtletungsten.model.league;

/**
 * What one player did in one fixture. Everyone picked has one, even if they neither batted nor bowled.
 *
 * @param innings     how many innings they batted in
 * @param dismissals  how many of those ended with them out
 * @param highScore   the most runs they made in one innings
 * @param ballsBowled legal balls
 * @param bestWickets the most wickets they took in one innings
 * @param bestRuns    the runs they conceded in the innings of those best figures, or {@code null} if they took no
 *                    wicket, or the result was saved before it was kept
 * @param captain     whether they captained their side, which the winter counts as experience of the job; false
 *                    for everyone in a result saved before it was kept
 */
public record PlayerPerformance(int playerId, int clubId, int innings, int dismissals, int runs, int ballsFaced,
                                int highScore, int ballsBowled, int runsConceded, int wickets, int bestWickets,
                                int catches, int stumpings, Integer bestRuns, boolean captain) {

    /**
     * A performance by someone who didn't captain.
     */
    public PlayerPerformance(int playerId, int clubId, int innings, int dismissals, int runs, int ballsFaced,
                             int highScore, int ballsBowled, int runsConceded, int wickets, int bestWickets,
                             int catches, int stumpings, Integer bestRuns) {
        this(playerId, clubId, innings, dismissals, runs, ballsFaced, highScore, ballsBowled, runsConceded, wickets,
                bestWickets, catches, stumpings, bestRuns, false);
    }

    public PlayerPerformance(int playerId, int clubId, int innings, int dismissals, int runs, int ballsFaced,
                             int highScore, int ballsBowled, int runsConceded, int wickets, int bestWickets,
                             int catches, int stumpings) {
        this(playerId, clubId, innings, dismissals, runs, ballsFaced, highScore, ballsBowled, runsConceded, wickets,
                bestWickets, catches, stumpings, null);
    }
}
