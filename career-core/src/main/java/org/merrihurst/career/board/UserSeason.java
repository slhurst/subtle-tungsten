package org.merrihurst.career.board;

import org.merrihurst.career.model.Division;

/**
 * How one of the user's seasons in a job ended, for their CV.
 *
 * @param division     the division the club played in
 * @param targetFinish what the board asked for, or 0 if the user had no targets
 */
public record UserSeason(int season, int clubId, Division division, int finalPosition, int clubsInDivision,
                         int targetFinish, boolean champions, boolean promoted, boolean relegated,
                         boolean cupWinner) {

    public static UserSeason of(int season, Division division, SeasonOutcome outcome, int targetFinish) {
        return new UserSeason(season, outcome.clubId(), division, outcome.finalPosition(), outcome.clubsInDivision(),
                targetFinish, outcome.champions(), outcome.promoted(), outcome.relegated(), outcome.cupWinner());
    }
}
