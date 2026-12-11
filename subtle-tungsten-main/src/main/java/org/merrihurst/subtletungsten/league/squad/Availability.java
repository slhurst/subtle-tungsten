package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.random.RandomGenerator;

/**
 * Whether a player can turn out for a fixture. Professionals always can; part-timers have day jobs.
 */
public final class Availability {
    private Availability() {
    }

    /**
     * Draws nothing for a full-time player.
     *
     * @param fullTime as in their contract
     */
    public static boolean free(boolean fullTime, Fixture fixture, RandomGenerator random) {
        return fullTime || random.nextDouble() < chanceFree(fixture);
    }

    static double chanceFree(Fixture fixture) {
        // A midweek cup tie means a day off work
        if (fixture.isCup()) {
            return 0.7;
        }
        return switch (fixture.format()) {
            case FOUR_DAY -> 0.8;
            case ONE_DAY -> 0.92;
            case T20 -> 0.95;
        };
    }
}
