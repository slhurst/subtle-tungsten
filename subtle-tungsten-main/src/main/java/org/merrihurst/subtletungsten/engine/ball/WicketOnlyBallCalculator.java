package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** For testing: every ball takes a wicket, whatever the batter's approach. */
@Component
@Profile("wicketOnly")
public class WicketOnlyBallCalculator implements BallCalculator {
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                  PitchAttributes pitch, int ballsFaced, int ballAge) {
        return new BallResult(0, true, batter, WicketType.BOWLED);
    }
}
