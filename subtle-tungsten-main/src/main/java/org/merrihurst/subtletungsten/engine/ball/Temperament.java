package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.players.BattingAttributes;

/**
 * Where a batter's innings and state of mind shift the odds: getting set, concentration, nerves and composure.
 * <p>
 * The odds in {@link BallOdds} are tuned to average cricket, new batters and set ones together, so a set batter is
 * safer and scores more than them, and a new one less. The factors say how much, for a set batter; a new one's follow
 * from {@link #NEW_BATTER_WICKET_RISK} and {@link #NEW_BATTER_SCORING}. They were picked to keep the simulated
 * averages where they were before getting set counted, and the Test and 50-over wicket factors lowered a little
 * when breaks, concentration and nerves came to count, to make up for the wickets those add. The shorter the
 * format, the sooner batters get out, so the more of their balls are faced while still getting set, and the
 * further a set batter is from average.
 *
 * @param setWicketFactor  multiplies the chance of a set batter getting out
 * @param setScoringFactor multiplies the chance of a set batter scoring off a ball
 */
record Temperament(double setWicketFactor, double setScoringFactor) {
    /**
     * How many balls a batter takes to get set, after which facing more makes no difference.
     */
    static final int BALLS_TO_GET_SET = 30;

    /**
     * How many times more likely a batter is to get out on the first ball they face than once set. Batters are
     * commonly reckoned to be around one and a half to twice as vulnerable early in an innings.
     */
    static final double NEW_BATTER_WICKET_RISK = 1.9;

    /**
     * How likely a batter is to score off the first ball they face, as a share of how likely once set.
     */
    static final double NEW_BATTER_SCORING = 0.8;

    /**
     * After a break (lunch, tea or stumps) a set batter has to get their eye in again, though not from scratch: they
     * start again as if they'd faced this many balls, so they're a little vulnerable for the first ten or so after it.
     */
    static final int BALLS_SET_AFTER_A_BREAK = 20;

    /**
     * How many balls a batter can face before their concentration starts to go.
     */
    static final int CONCENTRATION_LASTS = 150;

    /**
     * How much more likely a batter is to get out for every hundred balls they've faced beyond
     * {@link #CONCENTRATION_LASTS}, as tiredness and lapses of concentration creep in. It's slow: a batter who has
     * batted all day is only a little easier to get out than one who has just got set.
     */
    static final double CONCENTRATION_LAPSE_PER_HUNDRED_BALLS = 0.1;

    /**
     * The most that lost concentration adds to the chance of getting out, reached after 450 balls.
     */
    static final double MOST_CONCENTRATION_LAPSE = 0.3;

    /**
     * How many runs short of a hundred (or two hundred, and so on) a batter gets nervous: the nervous nineties.
     * Short of a fifty it's half as many runs, and half as strong.
     */
    static final int NERVOUS_RUNS = 10;

    /**
     * How far a batter's composure must be above their overall rating to shake off pressure and the nineties entirely,
     * or below it to feel them twice over (see {@link #calm}). It's more than the widest gap a career's batters are
     * given, so nobody generated sits at either end.
     */
    static final double COMPOSURE_POINTS = 20;

    /**
     * How many times more likely a batter in the nineties is to get out.
     */
    static final double NERVES_WICKET_RISK = 1.15;

    /**
     * How likely a batter in the nineties is to score off a ball, as a share of how likely otherwise: they're more
     * careful, and the fielding side sets the field to tie them down.
     */
    static final double NERVES_SCORING = 0.9;

    /**
     * @return how far the batter is from set, from 1 before their first ball to 0 once they've faced
     * {@link #BALLS_TO_GET_SET}. It fades with the square of the balls still to go, so it's strongest over their first
     * ten or so balls and has mostly gone by twenty
     */
    static double unsettled(int ballsFaced) {
        return Math.pow(Math.clamp(1 - ballsFaced / (double) BALLS_TO_GET_SET, 0, 1), 2);
    }

    /**
     * @return the balls the batter counts as having faced towards getting set: all of them, unless a break has sent a
     * set batter back to {@link #BALLS_SET_AFTER_A_BREAK}
     */
    static int settled(BatterState batter) {
        return Math.min(batter.ballsFaced(), batter.ballsSinceBreak() + BALLS_SET_AFTER_A_BREAK);
    }

    /**
     * Adjusts an approach for how set the batter is, as {@link #whenFaced(Approach, BatterState)} does for a batter
     * with no runs who hasn't been through a break.
     *
     * @param ballsFaced how many balls the batter has already faced this innings
     */
    Approach whenFaced(Approach approach, int ballsFaced) {
        return whenFaced(approach, BatterState.faced(ballsFaced));
    }

    /**
     * Adjusts an approach for where the batter's innings has got to:
     * <ul>
     *     <li>a new batter hasn't got their eye in, so is more likely to get out and less likely to score, until
     *     they've faced {@link #BALLS_TO_GET_SET} balls</li>
     *     <li>a break unsettles a set batter, who starts again as if they'd faced {@link #BALLS_SET_AFTER_A_BREAK}</li>
     *     <li>a long innings wears down concentration (see {@link #CONCENTRATION_LASTS})</li>
     *     <li>nearing a hundred, or less so a fifty, makes a batter nervous (see {@link #NERVOUS_RUNS})</li>
     * </ul>
     * Only the odds change, not how many numbers are drawn, so seeded simulations stay deterministic.
     */
    Approach whenFaced(Approach approach, BatterState batter) {
        return whenFaced(approach, batter, 1);
    }

    /**
     * As {@link #whenFaced(Approach, BatterState)}, for a batter who feels the nineties as much as {@code calm} says
     * (see {@link #calm}): both the risk they add and the care that slows the scoring, as a batter who doesn't feel
     * them plays on as before. A calm of 1 multiplies exactly, so leaves the odds exactly as they were.
     */
    Approach whenFaced(Approach approach, BatterState batter, double calm) {
        Approach set = gettingSet(approach, settled(batter));
        double nerves = nerves(batter.runs()) * calm;
        double wicketFactor = concentration(batter.ballsFaced()) * (1 + (NERVES_WICKET_RISK - 1) * nerves);
        double scoringFactor = 1 - (1 - NERVES_SCORING) * nerves;
        return new Approach(set.wicketFactor() * wicketFactor, set.scoringFactor() * scoringFactor,
                set.boundaryFactor(), set.sixFactor());
    }

    /**
     * @return what lost concentration multiplies the chance of getting out by: 1 until the batter has faced
     * {@link #CONCENTRATION_LASTS} balls, then rising slowly to at most {@code 1 + }{@link #MOST_CONCENTRATION_LAPSE}
     */
    static double concentration(int ballsFaced) {
        double beyond = Math.max(0, ballsFaced - CONCENTRATION_LASTS) / 100.0;
        return 1 + Math.min(MOST_CONCENTRATION_LAPSE, beyond * CONCENTRATION_LAPSE_PER_HUNDRED_BALLS);
    }

    /**
     * @return how nervous a batter on this score is, from 0 to 1: fully within {@link #NERVOUS_RUNS} of a hundred
     * (or two hundred, and so on), half within half as many of a fifty (or one hundred and fifty), and otherwise not
     * at all
     */
    static double nerves(int runs) {
        int pastHundreds = runs % 100;
        if (pastHundreds >= 100 - NERVOUS_RUNS) {
            return 1;
        }
        return pastHundreds < 50 && pastHundreds >= 50 - NERVOUS_RUNS / 2 ? 0.5 : 0;
    }

    /**
     * @return how much of what pressure and the nineties do to the batter they feel: 1 for a batter
     * whose composure equals their overall rating, falling evenly to none {@link #COMPOSURE_POINTS} above it and
     * rising to twice as much as far below
     */
    static double calm(BattingAttributes batting) {
        return Math.clamp(1 - (batting.composure() - batting.overallRating()) / COMPOSURE_POINTS, 0, 2);
    }

    /**
     * The effect fades with the square of the balls still to go before the batter is set, so it's strongest over
     * their first ten or so balls and has mostly gone by twenty.
     */
    private Approach gettingSet(Approach approach, int ballsFaced) {
        double unsettled = unsettled(ballsFaced);
        double wicketFactor = setWicketFactor * (1 + (NEW_BATTER_WICKET_RISK - 1) * unsettled);
        double scoringFactor = setScoringFactor * (1 - (1 - NEW_BATTER_SCORING) * unsettled);
        return new Approach(approach.wicketFactor() * wicketFactor, approach.scoringFactor() * scoringFactor,
                approach.boundaryFactor(), approach.sixFactor());
    }
}
