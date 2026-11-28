package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.merrihurst.subtletungsten.BallOdds.NEUTRAL_EDGE;

@Component
@Profile("probabilityBased")
public class ProbabilityBasedBallCalculator implements BallCalculator {
    private final RandomGenerator random;

    public ProbabilityBasedBallCalculator() {
        this.random = RandomGenerator.getDefault();
    }

    public ProbabilityBasedBallCalculator(long seed) {
        this.random = RandomGeneratorFactory.getDefault().create(seed);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType) {
        BallOdds odds = BallOdds.of(matchType);

        // Positive when the batter is better than the bowler, relative to an average match-up
        int edge = batter.battingAttributes().overallRating() - bowler.bowlingAttributes().overallRating() - NEUTRAL_EDGE;

        if (odds.wicket(random, edge)) {
            return new BallResult(0, true, batter, getWicketType(random));
        }
        return new BallResult(odds.runs(random, edge), false, batter, null);
    }
}
