package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

public record BattingAttributes(int overallRating, BattingHand hand) {

    public BattingAttributes {
        Objects.requireNonNull(hand, "hand");
    }

    /**
     * A right-handed batter.
     */
    public BattingAttributes(int overallRating) {
        this(overallRating, BattingHand.RIGHT);
    }
}
