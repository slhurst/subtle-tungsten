package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Random;

@Component
@Profile("!wicketOnly & !wicketLikely")
public class ProbabilityBasedBallCalculator implements BallCalculator {
    private final Random random;

    public ProbabilityBasedBallCalculator() {
        this.random = new Random(42);
    }

    public ProbabilityBasedBallCalculator(long seed) {
        this.random = new Random(seed);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType) {
        DetailedCalculator detailedCalculator;
        switch (matchType) {
            case TEST -> {
                detailedCalculator = new TestCalculator(random);
            }
            case FIFTY_OVER -> {
                detailedCalculator = new OdiCalculator(random);
            }
            case TWENTY_OVER -> {
                detailedCalculator = new Twenty20Calculator(random);
            }
            default -> throw new IllegalStateException("Unexpected value: " + matchType);
        }

        if (detailedCalculator.wicket(bowler, batter)) {
            return new BallResult(0, true, batter, getWicketType(random));
        }
        return new BallResult(detailedCalculator.runs(), false, batter, null);

    }

    private static abstract class DetailedCalculator {
        protected final Random random;

        public DetailedCalculator(Random random) {
            this.random = random;
        }
        abstract boolean wicket(Player bowler, Player batter);
        abstract int runs();
    }

    private static class TestCalculator extends DetailedCalculator {

        public TestCalculator(Random random) {
            super(random);
        }

        public boolean wicket(Player bowler, Player batter) { // P(wicket) 1/60
            return random.nextInt(Math.max(70 + (batter.getBattingAttributes().getOverallRating() - bowler.getBowlingAttributes().getOverallRating()), 10)) == 0;
        }

        public int runs() { // P(wicket) 1/60
            if (random.nextInt(4) == 0) { //P(runs) 1/4
                int numberOfRunsDecider = random.nextInt(118);
                if (numberOfRunsDecider < 2) { // P(6) 2/150
                    return 6;
                } else if (numberOfRunsDecider < 32) { // P(4) 30/150
                    return 4;
                } else if (numberOfRunsDecider < 34) { // P(3) 4/150
                    return 3;
                } else if (numberOfRunsDecider < 54) { // P(2) 20/150 (to make the numbers add up)
                    return 2;
                } else {
                    return 1;
                }
            } else {
                return 0;
            }
        }
    }

    private static class OdiCalculator extends DetailedCalculator {
        public OdiCalculator(Random random) {
            super(random);
        }

        @Override
        boolean wicket(Player bowler, Player batter) {
            return false;
        }

        @Override
        int runs() {
            return 0;
        }
    }

    private static final class Twenty20Calculator extends DetailedCalculator {

        public Twenty20Calculator(Random random) {
            super(random);
        }

        @Override
        boolean wicket(Player bowler, Player batter) {
            return false;
        }

        @Override
        int runs() {
            return 0;
        }
    }

}
