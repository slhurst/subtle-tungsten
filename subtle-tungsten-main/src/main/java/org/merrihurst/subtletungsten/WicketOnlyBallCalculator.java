package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("wicketOnly")
public class WicketOnlyBallCalculator implements BallCalculator {
    @Override
    public BallResult calculateBall(Player bowler, Player batter, Team fieldingTeam) {
        return new BallResult(0, true, batter, WicketType.BOWLED, );
    }
}
