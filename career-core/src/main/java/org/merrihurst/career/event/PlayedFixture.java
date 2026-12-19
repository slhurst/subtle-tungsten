package org.merrihurst.career.event;

import org.merrihurst.career.model.FixtureResult;

import java.util.Objects;
import java.util.Set;

/**
 * What comes of simulating a fixture.
 *
 * @param injured the ids of the players injured during it
 */
public record PlayedFixture(FixtureResult result, Set<Integer> injured) {
    public PlayedFixture {
        Objects.requireNonNull(result, "result");
        injured = Set.copyOf(injured);
    }
}
