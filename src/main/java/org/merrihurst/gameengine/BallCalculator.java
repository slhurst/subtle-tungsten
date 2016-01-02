package org.merrihurst.gameengine;

import org.merrihurst.gameengine.model.players.Batter;
import org.merrihurst.gameengine.model.players.Bowler;
import org.merrihurst.gameengine.model.Pitch;
import org.merrihurst.gameengine.model.Result;

public class BallCalculator {

    public Result calculateBall(Bowler bowler, Batter batter, Pitch pitch) {
        return new Result(0,1);
    }
}
