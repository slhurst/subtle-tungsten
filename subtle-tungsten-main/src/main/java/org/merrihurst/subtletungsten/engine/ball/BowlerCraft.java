package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;

/**
 * What a bowler's finer detail ({@link BowlingDetail}) does to a ball, in one place so that the calculator, the minds
 * and the captain go by the same measures. Each goes by the gap between a detail and its headline, and a gap of zero
 * gives exactly the factor or edge that leaves the sum it's put into as it was, so a bowler with no detail of their
 * own bowls as everyone did before there was any (see {@code docs/player-attributes.md}). Nothing here draws a number.
 */
public final class BowlerCraft {

    /**
     * The rating points the steepest bounce a seamer of full pace can find above their overall rating takes off the
     * batter's survival edge for each point of it. A quarter, half what movement is worth, as only the short and
     * back-of-a-length balls climb.
     */
    static final double BOUNCE_WEIGHT = 0.25;

    /**
     * The rating points each point of a spinner's flight above their overall rating takes off the batter's survival
     * edge, as a ball given air draws a batter out of their crease.
     */
    static final double FLIGHT_WEIGHT = 0.5;

    /**
     * The share of what flight takes off the survival edge that it adds to the scoring edge, as a ball tossed up can
     * be driven: so a spinner who flights it buys wickets with runs, and one who doesn't is hard to get away.
     */
    static final double FLIGHT_SCORING_SHARE = 0.5;

    /**
     * How many points of composure above a bowler's overall rating doubles the pressure their dot balls build, or as
     * far below it takes it all away. It's the batters' measure ({@link Temperament#COMPOSURE_POINTS}).
     */
    static final double COMPOSURE_POINTS = Temperament.COMPOSURE_POINTS;

    private BowlerCraft() {
    }

    /**
     * @return how many times their usual worth the conditions that help a seamer swing the ball (a new ball, cloud) are
     * to this one, as {@link AttributeBasedBallCalculator#movementFactor} is worked out from their movement, but from
     * their swing. A spinner's is their movement factor, as their swing is their movement
     */
    public static double swingFactor(BowlingAttributes bowling) {
        return factor(bowling.swing(), bowling);
    }

    /**
     * @return how many times its usual worth a seaming pitch is to this seamer, from their movement off the seam
     */
    public static double seamFactor(BowlingAttributes bowling) {
        return factor(bowling.seam(), bowling);
    }

    private static double factor(int movement, BowlingAttributes bowling) {
        return Math.clamp(1 + (movement - bowling.overallRating())
                / AttributeBasedBallCalculator.MOVEMENT_POINTS_PER_CONDITIONS, 0, 2);
    }

    /**
     * @return what a seamer's bounce takes off the batter's survival edge: {@link #BOUNCE_WEIGHT} of its gap from their
     * overall rating, as far as they're quick enough for the short ball to threaten (see
     * {@link AttributeBasedBallCalculator#shortBallThreat}). Nothing for a spinner, or for a gap of zero
     */
    static double bounceEdge(BowlingAttributes bowling, Category category) {
        int gap = bowling.bounce() - bowling.overallRating();
        return gap == 0 ? 0 : gap * BOUNCE_WEIGHT * AttributeBasedBallCalculator.shortBallThreat(bowling, category);
    }

    /**
     * @return what a spinner's flight takes off the batter's survival edge: {@link #FLIGHT_WEIGHT} of its gap from
     * their overall rating. Nothing for a seamer
     */
    static double flightEdge(BowlingAttributes bowling) {
        int gap = bowling.flight() - bowling.overallRating();
        return gap == 0 ? 0 : gap * FLIGHT_WEIGHT;
    }

    /**
     * @return how many times its usual pressure a run of dot balls builds with this bowler on: 1 when their composure
     * equals their overall rating, as a bowler who keeps their control keeps the batters tied down, rising evenly to 2
     * {@link #COMPOSURE_POINTS} above it and falling to none as far below
     */
    static double squeeze(BowlingAttributes bowling) {
        return Math.clamp(1 + (bowling.composure() - bowling.overallRating()) / COMPOSURE_POINTS, 0, 2);
    }

    /**
     * @return how much of a big occasion's nerves tell on the bowler: 1 when their composure equals their overall
     * rating, falling evenly to none {@link #COMPOSURE_POINTS} above it and rising to twice as much as far below, as
     * a batter's composure does for them ({@link Temperament#calm})
     */
    public static double calm(BowlingAttributes bowling) {
        return Math.clamp(1 - (bowling.composure() - bowling.overallRating()) / COMPOSURE_POINTS, 0, 2);
    }
}
