package org.merrihurst.subtletungsten.league.board;

/**
 * How a club's season ended.
 *
 * @param cupRound the furthest cup round it played in, or 0 if it never entered
 */
public record SeasonOutcome(int clubId, int finalPosition, int clubsInDivision, boolean champions, boolean promoted,
                            boolean relegated, boolean cupWinner, int cupRound) {
}
