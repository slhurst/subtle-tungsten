package org.merrihurst.subtletungsten.league.motorsport;

import java.util.List;

import org.merrihurst.subtletungsten.model.league.FixtureResult;

/**
 * A race's own detail, as the motorsport's payload of a result: every car in the order it finished, the retired last.
 * A career keeps a result's detail but not its players' figures (see {@link FixtureResult#slim}), so whatever the
 * tables and the drivers' championship count is here. The core keeps it and never opens it.
 */
record Grid(List<Car> cars) implements FixtureResult.Detail {

    /**
     * @param place where the car finished, or 0 if it retired
     */
    record Car(int driverId, int teamId, int place, int points) {
        boolean finished() {
            return place > 0;
        }
    }

    Grid {
        cars = List.copyOf(cars);
    }

    static Grid of(FixtureResult result) {
        return (Grid) result.detail();
    }
}
