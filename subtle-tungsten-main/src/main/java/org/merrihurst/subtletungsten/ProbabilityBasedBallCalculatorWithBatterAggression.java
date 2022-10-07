package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Random;

import static org.merrihurst.subtletungsten.model.players.BattingAttributes.MAX_AGGRESSION;

@Component
@Profile("batterAggression")
public class ProbabilityBasedBallCalculatorWithBatterAggression implements BallCalculator {
    private static final int BASE_BALLS_PER_WICKET = 60;
    private final Random random;

    public ProbabilityBasedBallCalculatorWithBatterAggression() {
        this.random = new Random(42);
    }

    public ProbabilityBasedBallCalculatorWithBatterAggression(long seed) {
        this.random = new Random(seed);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter) {

        if (wicket(bowler, batter)) {
            return new BallResult(0, true, batter);
        }
        return new BallResult(runs(batter.getBattingAttributes().getAggression()), false, batter);

    }

    private boolean wicket(Player bowler, Player batter) { // P(wicket) 1/60
        int ballsPerWicket = BASE_BALLS_PER_WICKET;
        int abilityFactor = batter.getBattingAttributes().getOverallRating() - bowler.getBowlingAttributes().getOverallRating();
        ballsPerWicket+=abilityFactor;
        ballsPerWicket = factorAggression(ballsPerWicket, batter.getBattingAttributes().getAggression());

        return random.nextInt(Math.max(ballsPerWicket, 10)) == 0; // Never go less than 10 balls (arbitrary)
    }

    private static int factorAggression(int ballsPerWicket, int aggression) {
        int upper = ballsPerWicket*2;
        int lower = ballsPerWicket/6;
        int step = (int)((upper-lower)/(double)MAX_AGGRESSION);
        return upper - step*aggression;
    }

    private int runs(int aggression) { // P(wicket) 1/60
        if ((random.nextInt(4*MAX_AGGRESSION)) * aggression/MAX_AGGRESSION <= MAX_AGGRESSION/6) { //P(runs) 1/4
            int numberOfRunsDecider = random.nextInt(118 * MAX_AGGRESSION);
            if (numberOfRunsDecider*MAX_AGGRESSION/aggression < (2 * MAX_AGGRESSION)) { // P(6) 2/150
                return 6;
            } else if (numberOfRunsDecider*MAX_AGGRESSION/aggression < (32 * MAX_AGGRESSION)) { // P(4) 30/150
                return 4;
            } else if (numberOfRunsDecider*MAX_AGGRESSION/aggression < (34 * MAX_AGGRESSION)) { // P(3) 4/150
                return 3;
            } else if (numberOfRunsDecider*MAX_AGGRESSION/aggression < (54 * MAX_AGGRESSION)) { // P(2) 20/150 (to make the numbers add up)
                return 2;
            } else {
                return 1;
            }
        } else {
            return 0;
        }
    }

    public static void main(String[] args) {
        for (int aggression = 1; aggression <= MAX_AGGRESSION; aggression++) {
                int ballsPerWicket = factorAggression(BASE_BALLS_PER_WICKET, aggression);
                System.out.println("Aggression "+ aggression + " has balls per wicket: "+ ballsPerWicket);
        }
        for (int aggression = 1; aggression <= MAX_AGGRESSION; aggression++) {
            int ballsPerWicket = factorAggression(BASE_BALLS_PER_WICKET, aggression);
            System.out.println("Aggression "+ aggression + " has balls per wicket: "+ ballsPerWicket);
        }
    }

}
