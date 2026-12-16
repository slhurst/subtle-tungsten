package org.merrihurst.subtletungsten.league.board;

/**
 * How a club's season ended.
 *
 * @param cupRound the furthest cup round it played in, or 0 if it never entered
 * @param awards   how many player and young player of the season awards its players won
 */
public record SeasonOutcome(int clubId, int finalPosition, int clubsInDivision, boolean champions, boolean promoted,
                            boolean relegated, boolean cupWinner, int cupRound, int awards) {

    /**
     * A season in which no player of the club's won an award.
     */
    public SeasonOutcome(int clubId, int finalPosition, int clubsInDivision, boolean champions, boolean promoted,
                         boolean relegated, boolean cupWinner, int cupRound) {
        this(clubId, finalPosition, clubsInDivision, champions, promoted, relegated, cupWinner, cupRound, 0);
    }

    public SeasonOutcome withAwards(int won) {
        return new SeasonOutcome(clubId, finalPosition, clubsInDivision, champions, promoted, relegated, cupWinner,
                cupRound, won);
    }
}
