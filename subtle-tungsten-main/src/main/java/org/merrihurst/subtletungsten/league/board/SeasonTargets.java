package org.merrihurst.subtletungsten.league.board;

/**
 * What a board asks of its manager for a season.
 *
 * @param targetFinish the league position to finish in or better
 * @param cupRound     the cup round to reach, numbered as in a fixture
 * @param wageBudget   the most to be paid in wages a year, in pounds
 * @param raisedIn     the half of the season, 1 or 2, in which the manager last got the budget raised, or 0 if they
 *                     haven't
 */
public record SeasonTargets(int clubId, int targetFinish, int cupRound, long wageBudget, int raisedIn) {

    /**
     * Targets as a board first sets them.
     */
    public SeasonTargets(int clubId, int targetFinish, int cupRound, long wageBudget) {
        this(clubId, targetFinish, cupRound, wageBudget, 0);
    }
}
