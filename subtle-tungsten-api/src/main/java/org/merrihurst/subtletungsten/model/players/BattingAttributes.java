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
 * @param composure           temperament, from 0 to 100: how little the pressure of a match, a run of dot balls or the
 *                            nineties, tells on the batter
 */
public record BattingAttributes(int overallRating, int seamAbility, int spinAbility, int aggressiveAbility,
                                int defensiveAbility, BattingHand hand, int runningAbility, int powerAbility,
                                int shortBallAbility, int composure) {

    public BattingAttributes {
        Objects.requireNonNull(hand, "hand");
    }

    /**
     * A batter whose composure equals their overall rating, as for anyone nobody has rated it for.
     */
    public BattingAttributes(int overallRating, int seamAbility, int spinAbility, int aggressiveAbility,
                             int defensiveAbility, BattingHand hand, int runningAbility, int powerAbility,
                             int shortBallAbility) {
        this(overallRating, seamAbility, spinAbility, aggressiveAbility, defensiveAbility, hand, runningAbility,
                powerAbility, shortBallAbility, overallRating);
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

    /**
     * @return the same batter, with the given composure
     */
    public BattingAttributes withComposure(int composure) {
        return new BattingAttributes(overallRating, seamAbility, spinAbility, aggressiveAbility, defensiveAbility, hand,
                runningAbility, powerAbility, shortBallAbility, composure);
    }

    /**
     * @return whether the batter has abilities and traits of their own, rather than all equal to their overall rating,
     * as only those picked to bat have. Composure isn't counted, as it's given to those who have the rest
     */
    public boolean rated() {
        return seamAbility != overallRating || spinAbility != overallRating || aggressiveAbility != overallRating
                || defensiveAbility != overallRating || runningAbility != overallRating
                || powerAbility != overallRating || shortBallAbility != overallRating;
    }
}
