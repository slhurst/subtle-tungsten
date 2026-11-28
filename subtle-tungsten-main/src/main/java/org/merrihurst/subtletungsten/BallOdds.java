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

    private static final BallOdds TEST = new BallOdds(60, new int[]{4, 118, 2, 32, 34, 54});
    private static final BallOdds FIFTY_OVER = new BallOdds(36, new int[]{2, 150, 8, 53, 8, 45});
    private static final BallOdds TWENTY_OVER = new BallOdds(17, new int[]{2, 80, 8, 30, 1, 20});

    private final int ballsPerWicket;
    /** 1 in [0] balls scores; then of [1], below [2] is a 6, [3] a 4, [4] a 3, [5] a 2, and the rest a 1 */
    private final int[] runThresholds;

    private BallOdds(int ballsPerWicket, int[] runThresholds) {
        this.ballsPerWicket = ballsPerWicket;
        this.runThresholds = runThresholds;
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
        if (random.nextDouble() >= skillFactor / runThresholds[0]) {
            return 0;
        }
        int numberOfRunsDecider = random.nextInt(runThresholds[1]);
        if (numberOfRunsDecider < runThresholds[2]) {
            return 6;
        } else if (numberOfRunsDecider < runThresholds[3]) {
            return 4;
        } else if (numberOfRunsDecider < runThresholds[4]) {
            return 3;
        } else if (numberOfRunsDecider < runThresholds[5]) {
            return 2;
        } else {
            return 1;
        }
    }
}
