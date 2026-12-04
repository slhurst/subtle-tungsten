package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;

/** For testing: most balls take a wicket, whatever the batter's approach. */
@Component
@Profile("wicketLikely")
public class WicketLikelyBallCalculator implements BallCalculator {
    private final RandomGenerator random = RandomGenerator.getDefault();
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                  PitchAttributes pitch, int ballsFaced, int ballAge) {
        if (random.nextInt(10) < 8) {
            return new BallResult(0, true, batter, getWicketType(random, bowler, aggression, pitch));
        } else {
            return new BallResult(1, false, batter, null);
        }
    }
}
