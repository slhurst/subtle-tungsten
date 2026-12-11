package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Region;

import java.util.Objects;

/**
 * The sort of player to generate.
 *
 * @param region   where their club is, which weights home players' names
 * @param strength roughly what their main ability would be in their prime, out of 100. A young or old player is weaker
 */
public record PlayerBrief(PlayerRole role, Nationality nationality, Region region, int age, int strength) {
    public PlayerBrief {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(nationality, "nationality");
        Objects.requireNonNull(region, "region");
    }
}
