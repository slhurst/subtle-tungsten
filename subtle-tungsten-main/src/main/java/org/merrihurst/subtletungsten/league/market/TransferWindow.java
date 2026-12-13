package org.merrihurst.subtletungsten.league.market;

import java.util.Optional;

/**
 * When clubs may trade. Week 0 and earlier is the off-season.
 */
public enum TransferWindow {
    PRE_SEASON, MID_SEASON;

    private static final int MID_SEASON_OPENS = 12;
    private static final int MID_SEASON_CLOSES = 13;

    /**
     * @return whether it's the last week of a window that's open, when a bid made would come too late to be answered
     */
    public static boolean closing(int week) {
        return week == MID_SEASON_CLOSES;
    }

    /**
     * @return the window that's open in the week, or else the last to have been open, the pre-season one's until the
     *         mid-season one opens
     */
    public static TransferWindow latest(int week) {
        return week >= MID_SEASON_OPENS ? MID_SEASON : PRE_SEASON;
    }

    public static Optional<TransferWindow> at(int week) {
        if (week <= 0) {
            return Optional.of(PRE_SEASON);
        }
        return week >= MID_SEASON_OPENS && week <= MID_SEASON_CLOSES ? Optional.of(MID_SEASON) : Optional.empty();
    }
}
