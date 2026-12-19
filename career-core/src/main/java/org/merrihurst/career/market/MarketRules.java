package org.merrihurst.career.market;

/**
 * The market's limits, which bind the user and the computer alike. Those that go by how big a squad is are the sport's
 * ({@link SquadSizes}).
 */
public final class MarketRules {
    public static final int MAX_LOANS_IN = 4;
    public static final int MAX_CONTRACT_SEASONS = 5;
    public static final int SEASON_WEEKS = 24;
    /**
     * The share, in percent, of the wages still to come under a contract that a club pays a player it releases. Half
     * makes letting a player go cheaper than keeping him, but never free.
     */
    public static final int SEVERANCE_SHARE = 50;
    /** What a youngster brought up from a club's academy is paid, as a share of the division's average wage. */
    public static final double YOUTH_WAGE = 0.3;
    /** The seasons a youngster's first contract runs for. */
    public static final int YOUTH_CONTRACT_SEASONS = 3;

    private MarketRules() {
    }
}
