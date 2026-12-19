package org.merrihurst.subtletungsten.league.motorsport;

import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

/**
 * What a driver did in a race, as the motorsport's payload of a performance, which the core keeps and never opens.
 *
 * @param place    where the driver finished, from one, or zero if they retired
 * @param points   the championship points their finish earned
 * @param crashed  whether they retired from an accident, which is what can hurt a driver
 */
record RaceFigures(int place, int points, boolean crashed) implements PlayerPerformance.Figures {

    boolean finished() {
        return place > 0;
    }
}
