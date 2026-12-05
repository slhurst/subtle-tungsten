package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;

/** For testing: most balls take a wicket, whatever the batter's approach. */
@Component
@Profile("wicketLikely")
public class WicketLikelyBallCalculator implements BallCalculator {
    private final RandomGenerator random = RandomGenerator.getDefault();
    @Override
    public BallResult calculateBall(Delivery delivery) {
        if (random.nextInt(10) < 8) {
            return wicket(random, delivery.bowler(), delivery.batter(), delivery.aggression(), delivery.pitch());
        } else {
            return new BallResult(1, false, delivery.batter(), null);
        }
    }
}
