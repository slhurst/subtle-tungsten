package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Random;

@Component
@Profile("wicketLikely")
public class WicketLikelyBallCalculator implements BallCalculator {
    private final Random random = new Random();
    @Override
    public BallResult calculateBall(Player bowler, Player batter, Team fieldingTeam) {
        if (random.nextInt(10) < 8) {
            return new BallResult(0, true, batter, getWicketType(random), );
        } else {
            return new BallResult(1, false, batter, null, );
        }
    }
}
