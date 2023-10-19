package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.Random;

import static org.merrihurst.subtletungsten.model.WicketType.*;

public interface BallCalculator {
    BallResult calculateBall(Player bowler, Player batter, Team fieldingTeam);

    default WicketType getWicketType(Random random) {
        //TODO update this for different match types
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

    default WicketType calculateRareDismissal(Random random) {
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
