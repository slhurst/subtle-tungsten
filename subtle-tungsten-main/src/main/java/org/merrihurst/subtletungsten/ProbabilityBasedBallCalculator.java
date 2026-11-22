package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

@Component
@Profile("!wicketOnly & !wicketLikely")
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
        Odds odds = switch (matchType) {
            case TEST -> new Odds(60, new int[]{4, 118, 2, 32, 34, 54});
            case FIFTY_OVER -> new Odds(36, new int[]{2, 150, 8, 53, 8, 45});
            case TWENTY_OVER -> new Odds(17, new int[]{2, 80, 8, 30, 1, 20});
        };

        if (wicket(odds.ballsPerWicket())) {
            return new BallResult(0, true, batter, getWicketType(random));
        }
        return new BallResult(runs(odds.runThresholds()), false, batter, null);
    }

    private record Odds(int ballsPerWicket, int[] runThresholds) {
    }

    private boolean wicket(int bound) { // P(wicket) 1/60
        return random.nextInt(bound) == 0;
//            TODO: Move this to the skill+probability based calculator when it exists
//            return random.nextInt(Math.max(70 + (batter.getBattingAttributes().getOverallRating() - bowler.getBowlingAttributes().getOverallRating()), 10)) == 0;
    }

    private int runs(int[] numbers) { // P(wicket) 1/60
        if (random.nextInt(numbers[0]) == 0) { //P(runs) 1/4
            int numberOfRunsDecider = random.nextInt(numbers[1]);
            if (numberOfRunsDecider < numbers[2]) { // P(6) 2/150
                return 6;
            } else if (numberOfRunsDecider < numbers[3]) { // P(4) 30/150
                return 4;
            } else if (numberOfRunsDecider < numbers[4]) { // P(3) 4/150
                return 3;
            } else if (numberOfRunsDecider < numbers[5]) { // P(2) 20/150 (to make the numbers add up)
                return 2;
            } else {
                return 1;
            }
        } else {
            return 0;
        }
    }

}
