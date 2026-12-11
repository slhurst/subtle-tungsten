package org.merrihurst.subtletungsten.model.league;

import java.util.Objects;

/**
 * A club. Its id never changes, because a career refers to clubs by id for years.
 *
 * @param population the people in its catchment, before any of it is shared with a neighbouring club
 * @param founded    the year it was founded
 * @param colour     its main colour, as a CSS hex colour
 * @param trim       its second colour, likewise
 */
public record Club(int id, String name, String shortName, ClubKind kind, Region region, int population, int founded,
                   String colour, String trim) {
    public Club {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(region, "region");
    }
}
