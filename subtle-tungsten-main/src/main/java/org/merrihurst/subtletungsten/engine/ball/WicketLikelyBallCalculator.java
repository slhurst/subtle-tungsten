package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;

/**
 * For testing: most balls take a wicket, whatever the batter's approach. A field other than the standard one changes
 * how many, as it does in the other calculators (see {@link FieldOdds#relative}): the extra wickets of an attacking
 * field are all catches, and the ones a defensive field saves would have been. A ground's boundary changes it by its
 * catches in the deep (see {@link GroundOdds}).
 */
@Component
@Profile("wicketLikely")
public class WicketLikelyBallCalculator implements BallCalculator {
    /** The chance of a wicket with the standard field. */
    static final double WICKET_CHANCE = 0.8;

    private final RandomGenerator random;

    public WicketLikelyBallCalculator() {
        this(RandomGenerator.getDefault());
    }

    WicketLikelyBallCalculator(RandomGenerator random) {
        this.random = random;
    }

    @Override
    public BallResult calculateBall(Delivery delivery) {
        // Capped at 1, as the field's factor always was, since every ball is already as likely a wicket as this
        // calculator allows: so a short ground's fewer catches take wickets away, and a long ground's more add none
        double field = FieldOdds.relative(delivery).wicketFactor() * groundWickets(delivery);
        double draw = random.nextDouble();
        if (draw < WICKET_CHANCE * Math.min(field, 1)) {
            // A Test's mix with a ball neither new nor old, as before the field counted: this calculator models
            // neither the format nor the ball
            return wicket(random, delivery.batter(), DismissalMix.of(delivery.bowler().bowlingAttributes().style(),
                    delivery.aggression(), delivery.pitch(), MatchType.TEST,
                    AttributeBasedBallCalculator.NEW_BALL_OVERS).withFewerCatches(field));
        }
        if (draw < WICKET_CHANCE * field) {
            return new BallResult(0, true, delivery.batter(), WicketType.CAUGHT);
        }
        return new BallResult(1, false, delivery.batter(), null);
    }

    /**
     * What the ground's catches in the deep do to the chance of a wicket, as in the other calculators. As every wicket
     * here would otherwise be one of the usual mix, that mix decides how many are catches.
     */
    private static double groundWickets(Delivery delivery) {
        GroundOdds ground = GroundOdds.of(delivery);
        if (ground.deepCatchFactor() == 1) {
            return 1;
        }
        // A Test's mix, as this calculator takes every wicket to be, whatever the format (see wicket above)
        DismissalMix mix = DismissalMix.of(delivery.bowler().bowlingAttributes().style(), delivery.aggression(),
                delivery.pitch(), MatchType.TEST, AttributeBasedBallCalculator.NEW_BALL_OVERS);
        return ground.wickets(mix, delivery);
    }
}
