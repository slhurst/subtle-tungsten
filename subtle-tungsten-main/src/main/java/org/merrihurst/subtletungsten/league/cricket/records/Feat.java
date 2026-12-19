package org.merrihurst.subtletungsten.league.cricket.records;

/**
 * The first time the manager did what an {@link Achievement} asks.
 *
 * @param week       the week of the season, or 0 for one that's a whole season's
 * @param clubId     the side they were managing
 * @param opponentId the side it was done against, or 0 for one that's a whole season's
 */
public record Feat(Achievement achievement, int season, int week, int clubId, int opponentId) {
}
