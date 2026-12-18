package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.List;

/**
 * A sport's rule for whom a club fields from its roster, as the computer's selectors pick. The career decides who is
 * fit, free and under contract (the {@link Candidate}s); only the sport knows what a side must have in it, such as
 * cricket's keeper and bowlers (see {@code docs/sports-framework.md}).
 */
public interface LineUp {

    /**
     * Picks without drawing anything, so that the same roster always gives the same side.
     *
     * @param roster the club's players, with their condition and whether they're free on the day
     * @throws IllegalStateException if the roster can't make a side the sport allows
     */
    Selection select(List<Candidate> roster, Fixture fixture);
}
