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

        // Positive when the batter is better than the bowler, relative to an average match-up
        int edge = batter.battingAttributes().overallRating() - bowler.bowlingAttributes().overallRating() - NEUTRAL_EDGE;

        if (wicket(odds.ballsPerWicket(), edge)) {
            return new BallResult(0, true, batter, getWicketType(random));
        }
        return new BallResult(runs(odds.runThresholds(), edge), false, batter, null);
    }

    /**
     * The batting rating minus the bowling rating in an average match-up (the best bowlers do most of the bowling,
     * so it's a little negative). The odds below are tuned to average cricket, so a match-up with this edge
     * gets them unchanged; this value was picked to keep the simulated averages where they were before skill counted.
     */
    static final int NEUTRAL_EDGE = -3;

    private record Odds(int ballsPerWicket, int[] runThresholds) {
    }

    private boolean wicket(int ballsPerWicket, int edge) { // P(wicket) 1/60 for an average match-up
        double skillFactor = Math.clamp(1 - edge / 100.0, 0.4, 2.0); // better batters get out less often
        return random.nextDouble() < skillFactor / ballsPerWicket;
    }

    private int runs(int[] numbers, int edge) {
        double skillFactor = Math.clamp(1 + edge / 200.0, 0.7, 1.3); // better batters score off more balls
        if (random.nextDouble() < skillFactor / numbers[0]) { //P(runs) 1/4 for an average match-up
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
