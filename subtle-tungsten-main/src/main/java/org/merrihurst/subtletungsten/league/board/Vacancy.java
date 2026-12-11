package org.merrihurst.subtletungsten.league.board;

/**
 * A club without a manager.
 *
 * @param season      when it fell vacant
 * @param week        likewise
 * @param userApplied whether the user has applied, which they may once
 */
public record Vacancy(int clubId, int season, int week, boolean userApplied) {
}
