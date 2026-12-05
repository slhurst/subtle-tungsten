package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

/**
 * How a player bats. Running, power and play against the short ball are traits that let two batters of the same overall
 * rating succeed in different ways. Each is rated on the same scale as the overall rating, and a batter whose traits
 * all equal it bats exactly as before they counted.
 *
 * @param overallRating       general batting ability
 * @param seamAbility         ability against seam movement
 * @param spinAbility         ability against spin
 * @param aggressiveAbility   ability when batting aggressively
 * @param defensiveAbility    ability when batting defensively
 * @param runningAbility      running between the wickets, from 0 to 100: a good runner turns more singles into twos and
 *                            is run out less
 * @param powerAbility        how far the batter favours boundaries over rotating the strike, from 0 to 100: a power
 *                            hitter hits more 4s and 6s but scores off fewer balls
 * @param shortBallAbility    ability against the short ball, from 0 to 100, which only quick bowlers test
 */
public record BattingAttributes(int overallRating, int seamAbility, int spinAbility, int aggressiveAbility,
                                int defensiveAbility, BattingHand hand, int runningAbility, int powerAbility,
                                int shortBallAbility) {

    public BattingAttributes {
        Objects.requireNonNull(hand, "hand");
    }

    /**
     * A batter whose traits all equal their overall rating, as for anyone nobody has rated them for.
     */
    public BattingAttributes(int overallRating, int seamAbility, int spinAbility, int aggressiveAbility,
                             int defensiveAbility, BattingHand hand) {
        this(overallRating, seamAbility, spinAbility, aggressiveAbility, defensiveAbility, hand, overallRating,
                overallRating, overallRating);
    }

    /**
     * A batter whose specific abilities and traits all equal their overall rating.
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
