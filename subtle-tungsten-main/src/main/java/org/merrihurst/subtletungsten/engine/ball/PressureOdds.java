package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.players.BattingAttributes;

/**
 * The format's numbers for {@link Pressure}.
 *
 * @param usualDotBalls  how many dot balls in a row pass without adding pressure. Batters in a Test score off
 *                       about one ball in four, so a run of several is ordinary there; in the shorter formats,
 *                       scoring off about every other ball, a run of four is already unusual
 * @param settledBalls   how many balls a partnership takes to be settled, the relief growing evenly until then;
 *                       about as long as a typical partnership in the format lasts
 */
record PressureOdds(int usualDotBalls, int settledBalls) {
    /**
     * How much more likely a batter is to get out for each dot ball in a row beyond the format's usual run of them.
     */
    static final double PRESSURE_PER_DOT_BALL = 0.04;

    /**
     * The most dot balls beyond the usual run that add to the pressure, so it tops out at 20% more likely to get out.
     * Batters dig in after a while, and an uncapped rise would turn a long maiden spell in a Test into a collapse.
     */
    static final int MOST_PRESSING_DOT_BALLS = 5;

    /**
     * How much less likely a batter is to get out once the partnership is settled, as a share of the usual chance.
     */
    static final double SETTLED_PARTNERSHIP_RELIEF = 0.1;

    /**
     * Multiplies the chance of a wicket on top of the pressure. Settled partnerships are commoner than long runs of dot
     * balls, so without it batters would get out about 6% less often than before pressure counted; this puts the
     * simulated averages back where they were. It was fitted with {@code InningsSimulatorRunner}'s calibration report,
     * so rerun that to refit it after changing the pressure or the wicket odds.
     */
    static final double PRESSURE_NEUTRAL_FACTOR = 1.06;

    /**
     * How much more likely a batter is to get out in a collapse, as a share of the usual chance, for each wicket in
     * quick succession beyond the first (see {@link Pressure#quickWickets}).
     */
    static final double COLLAPSE_WICKET_RISK = 0.1;

    /**
     * The most quick wickets beyond the first that count, so a collapse makes a wicket at most a fifth more likely.
     * Without a cap, one bad spell would snowball through the rest of the side.
     */
    static final int MOST_COLLAPSE_WICKETS = 2;

    int pressingDotBalls(Pressure pressure) {
        return Math.clamp(pressure.dotBalls() - usualDotBalls, 0, MOST_PRESSING_DOT_BALLS);
    }

    /**
     * @return whether the partnership has lasted long enough to be settled, and so give the batters its full relief
     */
    boolean settledPartnership(Pressure pressure) {
        return pressure.partnershipBalls() >= settledBalls;
    }

    /**
     * Adjusts an approach for the pressure the batting side is under: a run of dot balls makes a wicket a little more
     * likely, and a settled partnership a little less. A batter's nerves on a big occasion make it likelier still.
     * Only the odds change, not how many numbers are drawn, so seeded simulations stay deterministic.
     */
    Approach underPressure(Approach approach, Pressure pressure) {
        return underPressure(approach, pressure, 1);
    }

    /**
     * As {@link #underPressure(Approach, Pressure)}, for a batter who feels what pressure adds to the chance of a wicket
     * as much as {@code calm} says (see {@link Temperament#calm}): the dot balls and the occasion's nerves, not the
     * settled partnership's relief. A calm of 1 multiplies exactly, so leaves the odds exactly as they were.
     */
    Approach underPressure(Approach approach, Pressure pressure, double calm) {
        return underPressure(approach, pressure, calm, 1);
    }

    /**
     * As {@link #underPressure(Approach, Pressure, double)}, against a bowler whose dot balls build as many times their
     * usual pressure as {@code squeeze} says (see {@link BowlerCraft#squeeze}). A squeeze of 1 multiplies exactly, so
     * leaves the odds exactly as they were.
     */
    Approach underPressure(Approach approach, Pressure pressure, double calm, double squeeze) {
        int pressing = pressingDotBalls(pressure);
        double relief = SETTLED_PARTNERSHIP_RELIEF * Math.min(pressure.partnershipBalls() / (double) settledBalls, 1);
        double wicketFactor = PRESSURE_NEUTRAL_FACTOR * (1 + PRESSURE_PER_DOT_BALL * pressing * calm * squeeze)
                * (1 - relief);
        // Left alone in an ordinary match, so that it's decided exactly as before nerves counted
        if (pressure.nerves() > 0) {
            wicketFactor *= 1 + pressure.nerves() * calm;
        }
        return new Approach(approach.wicketFactor() * wicketFactor, approach.scoringFactor(),
                approach.boundaryFactor(), approach.sixFactor());
    }

    /**
     * Adjusts an approach for a collapse: two or more wickets in quick succession unsettle the batters, until the new
     * pair have been together a while (see {@link Pressure#QUICK_BALLS}). A batter feels it as much as {@code calm}
     * says (see {@link Temperament#calm}). Only a batter with traits of their own feels it
     * ({@link BattingAttributes#rated}), so one nobody has rated plays exactly as before collapses counted. The wicket odds were tuned before then; the few
     * wickets this adds are part of how real collapses come about, so they weren't tuned back out.
     */
    static Approach inACollapse(Approach approach, Pressure pressure, BattingAttributes batting) {
        int beyondFirst = Math.min(pressure.quickWickets() - 1, MOST_COLLAPSE_WICKETS);
        if (beyondFirst <= 0 || !batting.rated()) {
            return approach;
        }
        double wicketFactor = 1 + COLLAPSE_WICKET_RISK * beyondFirst * Temperament.calm(batting);
        return new Approach(approach.wicketFactor() * wicketFactor, approach.scoringFactor(),
                approach.boundaryFactor(), approach.sixFactor());
    }
}
