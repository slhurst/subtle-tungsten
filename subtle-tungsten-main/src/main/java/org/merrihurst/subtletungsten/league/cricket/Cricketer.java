package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.league.Athlete;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * Cricket's {@link Athlete}: a career's player as the match engine sees them, without any form. This package is
 * cricket's side of the career's seams (see {@code docs/sports-framework.md}), so cricket's code may look inside a
 * {@link LeaguePlayer} through it and the career's own code may not.
 *
 * @param player the player's attributes, which are equal by name as players are
 */
public record Cricketer(Player player) implements Athlete {

    public Cricketer {
        Objects.requireNonNull(player, "player");
    }

    @Override
    public String name() {
        return player.name();
    }

    /**
     * @return the cricketer a career's player is, which every player of a cricket career is
     */
    public static Player player(LeaguePlayer player) {
        return ((Cricketer) player.athlete()).player();
    }
}
