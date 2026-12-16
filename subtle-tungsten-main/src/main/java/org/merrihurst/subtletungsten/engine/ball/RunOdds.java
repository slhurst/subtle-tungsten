package org.merrihurst.subtletungsten.engine.ball;

import java.util.random.RandomGenerator;

/**
 * The odds of runs off a ball that isn't a wicket.
 *
 * @param scoringOneIn 1 in this many balls scores, for an average match-up. A whole number in every men's table, as
 *                     it was an int before the women's tables needed finer steps
 * @param outOf        a scoring ball draws a number below this
 * @param sixBelow     below this it's a 6
 * @param fourBelow    then below this it's a 4
 * @param threeBelow   then below this a 3
 * @param twoBelow     then below this a 2, and otherwise a 1
 */
record RunOdds(double scoringOneIn, int outOf, int sixBelow, int fourBelow, int threeBelow, int twoBelow) {
    /**
     * The most of the boundaries' share of a scoring draw that a six factor can give to sixes, so that however short a
     * ground's boundary, some of its boundaries are still fours.
     */
    static final double MOST_SIX_SHARE = 0.75;

    RunOdds {
        if (!(0 < sixBelow && sixBelow < fourBelow && fourBelow < threeBelow && threeBelow < twoBelow
                && twoBelow < outOf)) {
            throw new IllegalArgumentException("thresholds must be cumulative so every number of runs can happen");
        }
    }

    /**
     * @param edge positive when the batter is better than the bowler, relative to an average match-up
     */
    int runs(RandomGenerator random, double edge) {
        return runs(random, edge, Approach.NEUTRAL);
    }

    int runs(RandomGenerator random, double edge, Approach approach) {
        return runs(random, edge, approach, 1);
    }

    /**
     * Like {@link #runs(RandomGenerator, double, Approach)}, for a batter who takes {@code running} times the usual
     * share of 2s and 3s (see {@link Running#running}). It draws the same numbers however they run.
     */
    int runs(RandomGenerator random, double edge, Approach approach, double running) {
        double skillFactor = Math.clamp(1 + edge / 200.0, 0.7, 1.3); // better batters score off more balls
        if (random.nextDouble() >= skillFactor * approach.scoringFactor() / scoringOneIn) {
            return 0;
        }
        // A neutral approach draws exactly as before, so seeded results don't change
        double numberOfRunsDecider = approach.boundaryFactor() == 1 ? random.nextInt(outOf)
                : boundaryWeighted(random, approach.boundaryFactor());
        if (numberOfRunsDecider < sixBelow(approach.sixFactor())) {
            return 6;
        } else if (numberOfRunsDecider < fourBelow) {
            return 4;
        } else if (numberOfRunsDecider < stretched(threeBelow, running)) {
            return 3;
        } else if (numberOfRunsDecider < stretched(twoBelow, running)) {
            return 2;
        } else {
            return 1;
        }
    }

    /**
     * @return where the line between sixes and fours falls for a ball whose share of sixes among the boundaries is
     * {@code sixFactor} times the format's. The boundaries keep their share of the draw, so a draw that was a 4 or a 6
     * still is one, and only which of the two changes. A factor of exactly 1 leaves the format's own line, so seeded
     * results don't change
     */
    private double sixBelow(double sixFactor) {
        if (sixFactor == 1) {
            return sixBelow;
        }
        if (sixFactor < 1) {
            return sixBelow * sixFactor;
        }
        // Never below the format's own line, so that a factor over 1 never gives fewer sixes, even if a format's
        // share were ever over the cap
        return Math.max(sixBelow, Math.min(sixBelow * sixFactor, fourBelow * MOST_SIX_SHARE));
    }

    /**
     * @return a threshold for 2s or 3s, moved so that its distance beyond the 4s' is {@code running} times as great.
     * As {@code running} is positive the thresholds stay in order, and as it's at most 2 (see
     * {@link Running#running}) they leave room for singles in every format.
     */
    private double stretched(int threshold, double running) {
        return fourBelow + (threshold - fourBelow) * running;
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
        int boundaries = fourBelow;
        double decider = random.nextDouble() * (boundaries * boundaryFactor + outOf - boundaries);
        return decider < boundaries * boundaryFactor ? decider / boundaryFactor : decider - boundaries * (boundaryFactor - 1);
    }
}
