package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;
import java.util.Map;

/**
 * A season's honours: who won each division and the cup, and who moved.
 *
 * @param champions by division, the club on top of its final table
 * @param cupWinner a club's id
 */
public record Honour(int season, Map<Division, Integer> champions, int cupWinner, List<ClubMove> moves) {

    public Honour {
        champions = Map.copyOf(champions);
        moves = List.copyOf(moves);
    }
}
