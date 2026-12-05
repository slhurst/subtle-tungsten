package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * A chance the fielding side let go: the batter would have been out had it been taken.
 *
 * @param type    how they would have been out, e.g. {@link WicketType#CAUGHT} for a dropped catch
 * @param fielder who let it go
 */
public record MissedChance(WicketType type, Player fielder) {

    public MissedChance {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(fielder, "fielder");
        if (type != WicketType.CAUGHT && type != WicketType.STUMPED) {
            throw new IllegalArgumentException("Only a catch or a stumping can be missed, not " + type);
        }
    }
}
