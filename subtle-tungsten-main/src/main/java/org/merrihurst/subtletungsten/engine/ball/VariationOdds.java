package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.pitch.Variation;

/**
 * What a bowler's variation does to a ball's odds, beyond what its movement does through {@link LandingEffect}: a
 * batter who doesn't pick it plays for the stock ball, and is likelier to be out and mistimes it, and one who does is
 * ready for it and better off than against the stock ball.
 * <p>
 * The two are set against each other so that a variation is worth about as much to the batters as to the bowlers over
 * all of those who bowl and face it (see {@code VariationReader} for how often it's picked). So it makes bowling no
 * better on average: it helps a bowler who hides it against a batter who can't pick it, at the expense of the rest.
 * {@code docs/bowling-variations.md} has the figures. A stock ball changes nothing.
 *
 * @param survival added to the batter's survival edge, in rating points
 * @param scoring  added to the batter's scoring edge
 */
record VariationOdds(double survival, double scoring) {

    /** A stock ball. */
    static final VariationOdds NONE = new VariationOdds(0, 0);

    /** What one kind of ball is worth to a batter who doesn't pick it, and to one who does. */
    private record Worth(VariationOdds missed, VariationOdds picked) {
        Worth(double missedSurvival, double missedScoring, double pickedSurvival, double pickedScoring) {
            this(new VariationOdds(missedSurvival, missedScoring), new VariationOdds(pickedSurvival, pickedScoring));
        }
    }

    private static final Worth GOOGLY = new Worth(-14, -8, 8, 6);
    /** A ball that goes straight on already gives a batter 3 points back for not turning (see {@link LandingEffect}). */
    private static final Worth TOP_SPINNER = new Worth(-12, -6, 3, 4);
    private static final Worth ARM_BALL = new Worth(-14, -4, 2, 2);
    /** It's bowled to stop runs: hit too early it goes nowhere or up in the air, and seen it sits up to be hit. */
    private static final Worth SLOWER_BALL = new Worth(-8, -16, 6, 11);
    private static final Worth CUTTER = new Worth(-10, -8, 6, 5);

    static VariationOdds of(Delivery delivery) {
        if (!(delivery.landing() instanceof Landing.Pitched pitched)) {
            return NONE;
        }
        Variation variation = pitched.trajectory().variation();
        return switch (variation.kind()) {
            case STOCK -> NONE;
            case GOOGLY -> googly(variation.picked() ? GOOGLY.picked() : GOOGLY.missed(), delivery);
            case TOP_SPINNER -> variation.picked() ? TOP_SPINNER.picked() : TOP_SPINNER.missed();
            case ARM_BALL -> variation.picked() ? ARM_BALL.picked() : ARM_BALL.missed();
            case SLOWER_BALL -> variation.picked() ? SLOWER_BALL.picked() : SLOWER_BALL.missed();
            case CUTTER -> variation.picked() ? CUTTER.picked() : CUTTER.missed();
        };
    }

    /**
     * The bowler's rating counts the way their stock ball turns (see
     * {@link AttributeBasedBallCalculator#RATING_FOR_TURNING_AWAY}), and a googly turns the other way, so it gives that
     * back, or earns it against a batter the stock ball turns in to.
     */
    private static VariationOdds googly(VariationOdds worth, Delivery delivery) {
        double turn = AttributeBasedBallCalculator.RATING_FOR_TURNING_AWAY
                * AttributeBasedBallCalculator.movementFactor(delivery.bowler().bowlingAttributes());
        boolean stockTurnsAway = delivery.bowler().bowlingAttributes()
                .turnsAwayFrom(delivery.batter().battingAttributes().hand());
        double edge = stockTurnsAway ? turn : -turn;
        return new VariationOdds(worth.survival() + edge, worth.scoring() + edge);
    }
}
