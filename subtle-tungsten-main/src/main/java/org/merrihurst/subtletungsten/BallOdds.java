package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.MatchType;

import java.util.random.RandomGenerator;

/**
 * The per-format odds of a wicket and of each number of runs, shared by {@link ProbabilityBasedBallCalculator} and
 * {@link AttributeBasedBallCalculator}, and the rules for shifting them by how much better the batter is than the
 * bowler.
 */
final class BallOdds {
    /**
     * The batting rating minus the bowling rating in an average match-up (the best bowlers do most of the bowling,
     * so it's a little negative). The odds below are tuned to average cricket, so a match-up with this edge
     * gets them unchanged; this value was picked to keep the simulated averages where they were before skill counted.
     */
    static final int NEUTRAL_EDGE = -3;

    /**
     * The odds of runs off a ball that isn't a wicket.
     *
     * @param scoringOneIn 1 in this many balls scores, for an average match-up
     * @param outOf        a scoring ball draws a number below this
     * @param sixBelow     below this it's a 6
     * @param fourBelow    then below this it's a 4
     * @param threeBelow   then below this a 3
     * @param twoBelow     then below this a 2, and otherwise a 1
     */
    private record RunOdds(int scoringOneIn, int outOf, int sixBelow, int fourBelow, int threeBelow, int twoBelow) {
        private RunOdds {
            if (!(0 < sixBelow && sixBelow < fourBelow && fourBelow < threeBelow && threeBelow < twoBelow
                    && twoBelow < outOf)) {
                throw new IllegalArgumentException("thresholds must be cumulative so every number of runs can happen");
            }
        }
    }

    // P(wicket) 1/60; P(runs) 1/4, of which P(6) 2/118, P(4) 30/118, P(3) 2/118, P(2) 20/118, P(1) 64/118
    private static final BallOdds TEST = new BallOdds(60, new RunOdds(4, 118, 2, 32, 34, 54));
    // P(wicket) 1/36; P(runs) 1/2, of which P(6) 8/150, P(4) 35/150, P(3) 5/150, P(2) 20/150, P(1) 82/150
    private static final BallOdds FIFTY_OVER = new BallOdds(36, new RunOdds(2, 150, 8, 43, 48, 68));
    // P(wicket) 1/17; P(runs) 1/2, of which P(6) 8/80, P(4) 17/80, P(3) 2/80, P(2) 11/80, P(1) 42/80
    private static final BallOdds TWENTY_OVER = new BallOdds(17, new RunOdds(2, 80, 8, 25, 27, 38));

    private final int ballsPerWicket;
    private final RunOdds runOdds;

    private BallOdds(int ballsPerWicket, RunOdds runOdds) {
        this.ballsPerWicket = ballsPerWicket;
        this.runOdds = runOdds;
    }

    static BallOdds of(MatchType matchType) {
        return switch (matchType) {
            case TEST -> TEST;
            case FIFTY_OVER -> FIFTY_OVER;
            case TWENTY_OVER -> TWENTY_OVER;
        };
    }

    /**
     * @param edge positive when the batter is better than the bowler, relative to an average match-up
     */
    boolean wicket(RandomGenerator random, double edge) {
        double skillFactor = Math.clamp(1 - edge / 100.0, 0.4, 2.0); // better batters get out less often
        return random.nextDouble() < skillFactor / ballsPerWicket;
    }

    /**
     * @param edge positive when the batter is better than the bowler, relative to an average match-up
     */
    int runs(RandomGenerator random, double edge) {
        double skillFactor = Math.clamp(1 + edge / 200.0, 0.7, 1.3); // better batters score off more balls
        if (random.nextDouble() >= skillFactor / runOdds.scoringOneIn()) {
            return 0;
        }
        int numberOfRunsDecider = random.nextInt(runOdds.outOf());
        if (numberOfRunsDecider < runOdds.sixBelow()) {
            return 6;
        } else if (numberOfRunsDecider < runOdds.fourBelow()) {
            return 4;
        } else if (numberOfRunsDecider < runOdds.threeBelow()) {
            return 3;
        } else if (numberOfRunsDecider < runOdds.twoBelow()) {
            return 2;
        } else {
            return 1;
        }
    }
}
