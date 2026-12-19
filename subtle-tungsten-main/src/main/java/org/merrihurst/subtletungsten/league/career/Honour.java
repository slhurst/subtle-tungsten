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
 * @param review    the final tables and the players of the year, or {@code null} for a season of the pre-history,
 *                  which kept only the order
 */
public record Honour(int season, Map<Division, Integer> champions, int cupWinner, List<ClubMove> moves,
                     Honour.Review review) {

    /**
     * What a sport keeps of a finished season beyond its order: cricket's final tables and players of the year. The
     * core only stores it, so each sport reads back its own.
     */
    public interface Review {
    }

    public Honour(int season, Map<Division, Integer> champions, int cupWinner, List<ClubMove> moves) {
        this(season, champions, cupWinner, moves, null);
    }

    public Honour {
        champions = Map.copyOf(champions);
        moves = List.copyOf(moves);
    }
}
