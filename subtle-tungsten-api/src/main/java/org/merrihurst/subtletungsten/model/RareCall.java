package org.merrihurst.subtletungsten.model;

/**
 * Something the umpires signal only once in many matches: a short run, or five penalty runs. {@code docs/rare-laws.md}
 * says which of the Laws' cases these are, and why the others are left out.
 */
public enum RareCall {
    /**
     * A batter turned for another run without making their ground, so one run fewer counts than the batters ran
     * (Law 18.4). They stay at the ends they ran to.
     */
    SHORT_RUN(0, 0),
    /**
     * The ball beat the bat and the keeper and hit a fielder's helmet left on the ground behind them, which costs the
     * fielding side five runs (Law 28.3). The ball counts as one of the over.
     */
    HELMET_STRUCK(5, 0),
    /** A fielder ran on the pitch after the side had been warned for it, which costs it five runs (Law 41.12). */
    FIELDER_ON_PITCH(5, 0),
    /**
     * The batters ran short on purpose, so none of their runs count, they go back to the ends they started from, and
     * the fielding side is given five (Law 18.5).
     */
    DELIBERATE_SHORT_RUN(0, 5),
    /** A batter ran on the pitch after the side had been warned for it, which gives the fielding side five (Law 41.14). */
    BATTER_ON_PITCH(0, 5);

    private final int toBattingSide;
    private final int toFieldingSide;

    RareCall(int toBattingSide, int toFieldingSide) {
        this.toBattingSide = toBattingSide;
        this.toFieldingSide = toFieldingSide;
    }

    /**
     * @return the penalty runs the batting side is given, which are extras charged to no bowler
     */
    public int toBattingSide() {
        return toBattingSide;
    }

    /**
     * @return the penalty runs the fielding side is given, which open its own innings
     */
    public int toFieldingSide() {
        return toFieldingSide;
    }
}
