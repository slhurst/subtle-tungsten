package org.merrihurst.subtletungsten.league.board;

/**
 * What a board asks of its manager for a season.
 *
 * @param targetFinish the league position to finish in or better
 * @param cupRound     the cup round to reach, numbered as in a fixture
 * @param wageBudget   the most to be paid in wages a year, in pounds
 */
public record SeasonTargets(int clubId, int targetFinish, int cupRound, long wageBudget) {
}
