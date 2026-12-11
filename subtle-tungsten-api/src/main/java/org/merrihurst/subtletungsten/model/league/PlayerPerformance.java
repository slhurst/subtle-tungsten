package org.merrihurst.subtletungsten.model.league;

/**
 * What one player did in one fixture. Everyone picked has one, even if they neither batted nor bowled.
 *
 * @param innings     how many innings they batted in
 * @param dismissals  how many of those ended with them out
 * @param highScore   the most runs they made in one innings
 * @param ballsBowled legal balls
 * @param bestWickets the most wickets they took in one innings
 */
public record PlayerPerformance(int playerId, int clubId, int innings, int dismissals, int runs, int ballsFaced,
                                int highScore, int ballsBowled, int runsConceded, int wickets, int bestWickets,
                                int catches, int stumpings) {
}
