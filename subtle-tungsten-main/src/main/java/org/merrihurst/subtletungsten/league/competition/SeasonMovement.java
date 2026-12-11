package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Map;

/**
 * How the pyramid changes at the end of a season.
 *
 * @param divisions      the clubs in each division next season
 * @param moves          every change of division, in the order they're made
 * @param refusedGrading the clubs that finished high enough to go up but were held down by their grounds
 */
public record SeasonMovement(Map<Division, List<Integer>> divisions, List<ClubMove> moves,
                             List<Integer> refusedGrading) {
    public SeasonMovement {
        divisions = Map.copyOf(divisions);
        moves = List.copyOf(moves);
        refusedGrading = List.copyOf(refusedGrading);
    }
}
