package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * A player in a career's world. {@link #player} is what the match engine sees, without any form. Names are unique within
 * a career, since players are equal by name.
 *
 * @param overseas  whether they count towards the limit of overseas players in an XI
 * @param potential the ceiling, out of 100, that their abilities grow towards
 * @param category  whose game they play, which never changes; a player saved before there were women's sides reads as
 *                  a man
 */
public record LeaguePlayer(int id, Player player, int age, String nationality, boolean overseas, int potential,
                           Category category) {
    public LeaguePlayer {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(nationality, "nationality");
        category = category == null ? Category.MEN : category;
    }

    /**
     * A man.
     */
    public LeaguePlayer(int id, Player player, int age, String nationality, boolean overseas, int potential) {
        this(id, player, age, nationality, overseas, potential, Category.MEN);
    }
}
