package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Objects;

/**
 * What a club brings to a crowd.
 *
 * @param people     the people in its catchment, after sharing it (see {@link Catchments})
 * @param popularity how popular it is
 * @param division   its division, or {@code null} for an amateur club
 */
public record Support(int people, Popularity popularity, Division division) {
    public Support {
        Objects.requireNonNull(popularity, "popularity");
    }

    /**
     * @return its tier in the pyramid, with amateur clubs below the National League
     */
    int tier() {
        return division == null ? 6 : division.tier();
    }

    double crowdFactor() {
        return division == null ? 0.1 : TierEconomics.of(division).crowdFactor();
    }
}
