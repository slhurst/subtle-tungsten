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
 * @param player the player's attributes. Players are equal by name, so cricketers are too, whatever their attributes:
 *               as a {@code LeaguePlayer} was when it held the player itself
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
     * @throws IllegalArgumentException if the player is another sport's
     */
    public static Player player(LeaguePlayer player) {
        if (player.athlete() instanceof Cricketer cricketer) {
            return cricketer.player();
        }
        throw new IllegalArgumentException(player.name() + " isn't a cricketer but a "
                + player.athlete().getClass().getSimpleName());
    }
}
