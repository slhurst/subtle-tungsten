package org.merrihurst.subtletungsten.league.motorsport;

import java.util.List;

import org.merrihurst.subtletungsten.model.league.FixtureResult;

/**
 * A race's own detail, as the motorsport's payload of a result: the drivers in the order they finished, the retired
 * last. The core keeps it and never opens it.
 */
record Grid(List<Integer> driversInOrder) implements FixtureResult.Detail {

    Grid {
        driversInOrder = List.copyOf(driversInOrder);
    }
}
