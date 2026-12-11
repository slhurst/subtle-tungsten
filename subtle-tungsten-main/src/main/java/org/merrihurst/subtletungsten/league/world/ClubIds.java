package org.merrihurst.subtletungsten.league.world;

/**
 * The fixed ranges of club ids. County and city clubs have theirs in {@code clubs.sql}.
 */
public final class ClubIds {
    public static final int FIRST_COUNTY = 1;
    public static final int LAST_COUNTY = 52;
    public static final int FIRST_WELSH_COUNTY = 40;
    public static final int FIRST_CITY = 53;
    public static final int LAST_CITY = 70;
    public static final int CARDIFF = 70;
    public static final int FIRST_AMATEUR = 1001;

    private ClubIds() {
    }

    /**
     * @return whether a county or city club is a Welsh one, so most of its players are
     */
    public static boolean isWelsh(int clubId) {
        return clubId >= FIRST_WELSH_COUNTY && clubId <= LAST_COUNTY || clubId == CARDIFF;
    }
}
