package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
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
        return new BallResult(runs(batter.getBattingAttributes().getAggression(), random), false, batter);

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

    private static int runs(int aggression, Random random1) { // P(wicket) 1/60
        if ((((random1.nextInt(4*MAX_AGGRESSION)) * (double)MAX_AGGRESSION)/aggression) <= MAX_AGGRESSION/6d) { //P(runs) 1/4
            int numberOfRunsDecider = random1.nextInt(118 );
            if (numberOfRunsDecider  < 2 ) { // P(6) 2/150
                return 6;
            } else if (numberOfRunsDecider  < 32 ) { // P(4) 30/150
                return 4;
            } else if (numberOfRunsDecider  < 34 ) { // P(3) 4/150
                return 3;
            } else if (numberOfRunsDecider  < 54 ) { // P(2) 20/150 (to make the numbers add up)
                return 2;
            } else {
                return 1;
            }
        } else {
            return 0;
        }
    }

    public static void main(String[] args) {
        Random random1 = new Random(42);
        for (int aggression = 1; aggression <= MAX_AGGRESSION; aggression++) {

            int ballsPerWicket = factorAggression(BASE_BALLS_PER_WICKET, aggression);
            System.out.println("Aggression "+ aggression + " has balls per wicket: "+ ballsPerWicket);
            int dotCounter = 0;
            int oneCounter = 0;
            int twoCounter = 0;
            int threeCounter = 0;
            int fourCounter = 0;
            int sixCounter = 0;
            for (int i = 0; i < 10000; i++) {
                int runs = runs(aggression, random1);
                switch (runs) {
                    case 0:
                        dotCounter++;
                        break;
                    case 1:
                        oneCounter++;
                        break;
                    case 2:
                        twoCounter++;
                        break;
                    case 3:
                        threeCounter++;
                        break;
                    case 4:
                        fourCounter++;
                        break;
                    case 6:
                        sixCounter++;
                        break;
                    default:
                        throw new IllegalStateException("Unexpected value: " + runs);
                }
            }
            System.out.println("Aggression "+ aggression + " has "+ dotCounter + " dots, "+ oneCounter + " ones, "+ twoCounter + " twos, "+ threeCounter + " threes, "+ fourCounter + " fours,  and "+ sixCounter + " sixes ");
            int totalRuns = oneCounter + twoCounter*2 + threeCounter*3 + fourCounter*4 + sixCounter*6;
            System.out.println("Aggression "+ aggression + " has " + totalRuns + " runs per 10000 balls");
        }
    }

}
