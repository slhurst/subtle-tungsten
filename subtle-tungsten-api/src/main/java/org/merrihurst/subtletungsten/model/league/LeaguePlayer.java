package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * A player in a career's world. {@link #player} is what the match engine sees, without any form. Names are unique within
 * a career, since players are equal by name.
 *
 * @param overseas  whether they count towards the limit of overseas players in an XI
 * @param potential the ceiling, out of 100, that their abilities grow towards
 */
public record LeaguePlayer(int id, Player player, int age, String nationality, boolean overseas, int potential) {
    public LeaguePlayer {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(nationality, "nationality");
    }
}
