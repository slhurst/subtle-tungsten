package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.Set;

/**
 * A fixture of this week played ahead of the week, while the user's own fixtures waited, kept until the week is played
 * so that it takes the fixture as it was.
 *
 * @param result  with every player's figures, which the week carries into their conditions and records
 * @param injured the ids of the players the match injured, as {@code PlayedFixture.injured}
 */
public record DecidedFixture(FixtureResult result, Set<Integer> injured) {

    public DecidedFixture {
        injured = injured == null ? Set.of() : Set.copyOf(injured);
    }
}
