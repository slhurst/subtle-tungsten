package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;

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
        return wicket(random, edge, Approach.NEUTRAL);
    }

    boolean wicket(RandomGenerator random, double edge, Approach approach) {
        double skillFactor = Math.clamp(1 - edge / 100.0, 0.4, 2.0); // better batters get out less often
        return random.nextDouble() < skillFactor * approach.wicketFactor() / ballsPerWicket;
    }

    /**
     * @param edge positive when the batter is better than the bowler, relative to an average match-up
     */
    int runs(RandomGenerator random, double edge) {
        return runs(random, edge, Approach.NEUTRAL);
    }

    int runs(RandomGenerator random, double edge, Approach approach) {
        double skillFactor = Math.clamp(1 + edge / 200.0, 0.7, 1.3); // better batters score off more balls
        if (random.nextDouble() >= skillFactor * approach.scoringFactor() / runOdds.scoringOneIn()) {
            return 0;
        }
        // A neutral approach draws exactly as before, so seeded results don't change
        double numberOfRunsDecider = approach.boundaryFactor() == 1 ? random.nextInt(runOdds.outOf())
                : boundaryWeighted(random, approach.boundaryFactor());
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

    /**
     * Draws a number from 0 to {@code outOf} like {@code random.nextInt(outOf)}, but with the 6s' and 4s' share of it
     * scaled by {@code boundaryFactor}, and the rest left as it is.
     * <p>
     * It draws from a line stretched to fit the bigger (or smaller) boundary share, then maps the draw back onto the
     * usual 0 to {@code outOf}: a draw in the stretched boundary part is shrunk back into 0 to {@code fourBelow}, and
     * one beyond it is shifted down by the stretch, so it lands where it would have without one. The result isn't
     * always a whole number, but only its place among the thresholds matters.
     */
    private double boundaryWeighted(RandomGenerator random, double boundaryFactor) {
        int boundaries = runOdds.fourBelow();
        double decider = random.nextDouble() * (boundaries * boundaryFactor + runOdds.outOf() - boundaries);
        return decider < boundaries * boundaryFactor ? decider / boundaryFactor : decider - boundaries * (boundaryFactor - 1);
    }

    /**
     * How a batter's {@link BattingAggression} scales the odds, on top of the batter's edge over the bowler.
     *
     * @param wicketFactor   multiplies the chance of a wicket
     * @param scoringFactor  multiplies the chance of scoring off a ball
     * @param boundaryFactor multiplies the share of scoring balls that go for 4 or 6
     */
    record Approach(double wicketFactor, double scoringFactor, double boundaryFactor) {
        static final Approach NEUTRAL = new Approach(1, 1, 1);

        /**
         * Attacking scores more, especially in boundaries, and gets out more; defending the reverse. The better the
         * batter's ability at that approach, the more it gains and the less it costs: a 100-rated attacker scores
         * faster than a 0-rated one and gets out less often doing it; a 100-rated defender is harder to dismiss and
         * gives up fewer runs.
         *
         * @param ability the batter's aggressive ability when attacking, or defensive ability when defending, 0–100
         */
        static Approach of(BattingAggression aggression, int ability) {
            double skill = Math.clamp(ability / 100.0, 0, 1);
            return switch (aggression) {
                case ATTACK -> new Approach(1.8 - 0.6 * skill, 1.1 + 0.15 * skill, 1.3 + 0.5 * skill);
                case NEUTRAL -> NEUTRAL;
                case DEFEND -> new Approach(0.8 - 0.3 * skill, 0.6 + 0.2 * skill, 0.5 + 0.3 * skill);
            };
        }

        /**
         * Like {@link #of(BattingAggression, int)}, with the ability that suits the approach: the batter's aggressive
         * ability when attacking (or playing neutral, when it doesn't matter), and defensive ability when defending.
         */
        static Approach of(BattingAggression aggression, BattingAttributes batting) {
            return of(aggression, aggression == BattingAggression.DEFEND ? batting.defensiveAbility() : batting.aggressiveAbility());
        }
    }
}
