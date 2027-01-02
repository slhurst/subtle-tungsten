package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Purpose;
import org.merrihurst.career.Streams;
import org.merrihurst.career.model.Fixture;

/**
 * Whether a player can turn out for a fixture. Professionals always can; part-timers have day jobs.
 */
public final class Availability {
    private Availability() {
    }

    /**
     * Each player's day is drawn from a generator of their own for the fixture, so it's the same whoever else is at the
     * club and whatever business it does. Draws nothing for a full-time player, so a part-timer who turns professional
     * is free at once.
     *
     * @param seed     the career's
     * @param fullTime as in their contract
     */
    public static boolean free(long seed, Fixture fixture, int playerId, boolean fullTime) {
        // The fixture and the player each have half of the number, so that no two pairs share a generator
        long pair = (fixture.id() << Integer.SIZE) + playerId;
        return fullTime || Streams.of(seed, Purpose.AVAILABILITY, fixture.season(), fixture.week(), pair).nextDouble()
                < chanceFree(fixture);
    }

    static double chanceFree(Fixture fixture) {
        // A midweek cup tie means a day off work
        if (fixture.isCup()) {
            return 0.7;
        }
        return CricketFormats.pick(fixture.format(), 0.8, 0.92, 0.95);
    }
}
