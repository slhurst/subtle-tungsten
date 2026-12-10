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
 * field are all catches, and the ones a defensive field saves would have been.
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
        double field = FieldOdds.relative(delivery).wicketFactor();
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
}
