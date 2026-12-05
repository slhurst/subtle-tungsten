package org.merrihurst.subtletungsten.model;

/**
 * A run scored other than off the bat. Wides and no-balls are the bowler's fault, so they're charged to the bowler and
 * the ball is bowled again; byes and leg-byes are not, and the ball counts.
 */
public enum Extra {
    /** Out of the batter's reach. The batter isn't counted as having faced it. */
    WIDE("wd", true),
    /** An illegal delivery, usually overstepping. The batter faces it and may score off it as well. */
    NO_BALL("nb", true),
    /** Runs taken when the ball passes the batter and the keeper. */
    BYE("b", false),
    /** Runs taken when the ball comes off the batter's body rather than the bat. */
    LEG_BYE("lb", false);

    private final String symbol;
    private final boolean rebowled;

    Extra(String symbol, boolean rebowled) {
        this.symbol = symbol;
        this.rebowled = rebowled;
    }

    /**
     * @return how a scorecard abbreviates it, e.g. {@code wd} or {@code lb}
     */
    public String symbol() {
        return symbol;
    }

    /**
     * @return whether the ball doesn't count towards the over and has to be bowled again. Such an extra also costs a
     * one-run penalty, charged to the bowler
     */
    public boolean rebowled() {
        return rebowled;
    }
}
