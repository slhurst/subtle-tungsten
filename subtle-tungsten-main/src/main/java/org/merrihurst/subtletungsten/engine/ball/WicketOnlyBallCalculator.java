package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** For testing: every ball takes a wicket, whatever the batter's approach. */
@Component
@Profile("wicketOnly")
public class WicketOnlyBallCalculator implements BallCalculator {
    @Override
    public BallResult calculateBall(Delivery delivery) {
        return new BallResult(0, true, delivery.batter(), WicketType.BOWLED);
    }
}
