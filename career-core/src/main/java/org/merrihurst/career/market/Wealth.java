package org.merrihurst.career.market;

import org.merrihurst.career.model.Division;

/**
 * How much more players ask of a club in wages, and selling clubs in fees, the richer it is for its division. Everyone
 * knows what a club has in the bank, so a club with more than it needs pays more for the same player. This is what
 * keeps a rich club's money from piling up for ever: there are only so many good players, so beyond a point money
 * can't buy a better side, but it pays more for the side it has. It treats the user's club and the computer's alike.
 */
public final class Wealth {
    /**
     * The seasons of a typical squad's wages at its level that a club may hold before anyone thinks it rich: a little
     * less than the middle club of a professional division holds, so that it's the richer half who pay more.
     */
    static final double FREE_SEASONS = 1.5;
    /** What each further season's wages adds to what a club is asked. */
    static final double PER_SEASON = 0.25;
    /** The most a club is asked against the going rate, however rich it is. */
    static final double MOST = 2;

    private Wealth() {
    }

    /**
     * @param cash  what the club has in the bank
     * @param squad the players in a typical squad ({@link SquadSizes#target()})
     * @return what the club is asked as a multiple of the going rate, from 1 to {@link #MOST}
     */
    public static double premium(long cash, Division division, int squad) {
        if (!division.professional()) {
            // Part-timers are paid too little for a club's savings to be measured against their wages
            return 1;
        }
        double seasons = cash / (double) (PlayerValuation.averageWage(division) * Math.max(1, squad));
        return Math.clamp(1 + PER_SEASON * (seasons - FREE_SEASONS), 1, MOST);
    }
}
