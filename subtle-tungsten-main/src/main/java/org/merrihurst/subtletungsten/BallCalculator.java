package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

public interface BallCalculator {
    BallResult calculateBall(Player bowler, Player batter);
}
