package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.random.RandomGenerator;

/**
 * Makes the young players of a youth intake. Whoever generates the world's players implements it, as names must stay
 * unique within a career and ids with them.
 */
public interface YoungPlayerGenerator {
    /**
     * @param clubId    the club whose youth system they come through
     * @param age       how old they are
     * @param ability   the overall rating their main discipline should start at
     * @param potential the ceiling they grow towards, no lower than the ability
     */
    record Prospect(int clubId, int age, int ability, int potential) {
    }

    LeaguePlayer youngPlayer(Prospect prospect, RandomGenerator random);
}
