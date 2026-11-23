package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

/**
 * Players are identified by name alone, so equality ignores their attributes.
 */
public record Player(String name, BattingAttributes battingAttributes, BowlingAttributes bowlingAttributes) {

    @Override
    public boolean equals(Object o) {
        return o instanceof Player player && Objects.equals(name, player.name);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(name);
    }

    public int speedInMph() {
        return bowlingAttributes.speedInMph();
    }
}
