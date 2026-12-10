package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * For testing: every ball takes a wicket, whatever the batter's approach or the field. The field only decides how: a
 * field that takes more wickets than the standard one does it with the catchers it adds (see
 * {@link FieldOdds#relative}), and any other is bowled through.
 */
@Component
@Profile("wicketOnly")
public class WicketOnlyBallCalculator implements BallCalculator {
    @Override
    public BallResult calculateBall(Delivery delivery) {
        WicketType type = FieldOdds.relative(delivery).wicketFactor() > 1 ? WicketType.CAUGHT : WicketType.BOWLED;
        return new BallResult(0, true, delivery.batter(), type);
    }
}
