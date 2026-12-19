package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.CupRoundDraw;

import java.util.List;
import java.util.Map;

/**
 * Where the season's cup has got to.
 *
 * @param nextRound the number of the round to draw next, from 1, or past the final once it's
 *                  been played
 * @param through   the clubs that won their last round, or had a bye. The next round's joiners come on top
 * @param drawn     the round drawn for the week now being played, or {@code null} between rounds
 * @param reached   by club, the furthest round it has played in this season
 * @param winner    the cup's winner once the final has been played, otherwise 0
 */
public record CupState(int nextRound, List<Integer> through, CupRoundDraw drawn, Map<Integer, Integer> reached,
                       int winner) {

    public CupState {
        through = List.copyOf(through);
        reached = Map.copyOf(reached);
    }

    public static CupState start() {
        return new CupState(1, List.of(), null, Map.of(), 0);
    }

    /**
     * @param rounds how many rounds the cup has ({@link org.merrihurst.subtletungsten.league.competition.CompetitionStructure#cupRounds})
     */
    public boolean over(int rounds) {
        return nextRound > rounds;
    }
}
