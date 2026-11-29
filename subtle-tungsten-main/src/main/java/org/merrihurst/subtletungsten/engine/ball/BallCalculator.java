package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.random.RandomGenerator;

import static org.merrihurst.subtletungsten.model.WicketType.*;

public interface BallCalculator {
    /**
     * Decides what happens off one ball.
     *
     * @param aggression how the batter has been told to play. Calculators that don't model aggression ignore it
     * @param pitch      how the pitch is playing. Calculators that don't model the pitch ignore it
     */
    BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                             PitchAttributes pitch);

    default WicketType getWicketType(RandomGenerator random) {
//        17% bowled/lbw each
//        60% caught
//        2% stumped
//        3% run out
//        1% other

        int indicator = random.nextInt(100);
        if (indicator < 17)
            return BOWLED;
        else if (indicator < 34)
            return LBW;
        else if (indicator < 94)
            return CAUGHT;
        else if (indicator < 96)
            return STUMPED;
        else if (indicator < 99)
            return RUN_OUT;
        else
            return calculateRareDismissal(random);
    }

    default WicketType calculateRareDismissal(RandomGenerator random) {
        int indicator = random.nextInt(100);
        if (indicator < 87)
            return HIT_WICKET;
        else if (indicator < 97)
            return OBSTRUCTING_THE_FIELD;
        else if (indicator < 98)
            return RETIRED_OUT;
        else if (indicator < 99)
            return HIT_THE_BALL_TWICE;
        else
            return TIMED_OUT;
    }
}
