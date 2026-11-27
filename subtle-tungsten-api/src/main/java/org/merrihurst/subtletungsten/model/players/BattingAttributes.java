package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

/**
 * @param overallRating     general batting ability
 * @param seamAbility       ability against seam movement
 * @param spinAbility       ability against spin
 * @param aggressiveAbility ability when batting aggressively
 * @param defensiveAbility  ability when batting defensively
 */
public record BattingAttributes(int overallRating, int seamAbility, int spinAbility, int aggressiveAbility,
                                int defensiveAbility, BattingHand hand) {

    public BattingAttributes {
        Objects.requireNonNull(hand, "hand");
    }

    /**
     * A batter whose specific abilities all equal their overall rating.
     */
    public BattingAttributes(int overallRating, BattingHand hand) {
        this(overallRating, overallRating, overallRating, overallRating, overallRating, hand);
    }

    /**
     * A right-handed batter.
     */
    public BattingAttributes(int overallRating) {
        this(overallRating, BattingHand.RIGHT);
    }
}
