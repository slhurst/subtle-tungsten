package org.merrihurst.subtletungsten.league.competition;

import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.*;

/**
 * The draw for one round of a knockout cup: data the core keeps between the draw and the round's results, whoever's
 * rules made it ({@link CompetitionStructure#drawCup}).
 *
 * @param round the round's number, from 1 for the first
 * @param ties the matches to be played
 * @param byes the clubs that go through without one
 */
public record CupRoundDraw(int round, List<Fixture> ties, List<Integer> byes) {
    public CupRoundDraw {
        if (round < 1) {
            throw new IllegalArgumentException("There is no cup round " + round);
        }
        ties = List.copyOf(ties);
        byes = List.copyOf(byes);
    }

    /**
     * @param results the results of at least this round's ties, each with a winner: a cup tie that's level or washed out
     *                is settled before it gets here, as cricket's is by a super over or a bowl-out
     * @return the clubs that go into the next round's draw, or after the final, the winner
     */
    public List<Integer> winners(Collection<FixtureResult> results) {
        Map<Long, FixtureResult> played = new HashMap<>();
        results.forEach(result -> played.put(result.fixtureId(), result));
        List<Integer> through = new ArrayList<>(byes);
        for (Fixture tie : ties) {
            FixtureResult result = Objects.requireNonNull(played.get(tie.id()), () -> "No result for " + tie);
            through.add(result.classification().winner()
                    .orElseThrow(() -> new IllegalArgumentException("Nobody won the cup tie: " + result)));
        }
        return List.copyOf(through);
    }
}
