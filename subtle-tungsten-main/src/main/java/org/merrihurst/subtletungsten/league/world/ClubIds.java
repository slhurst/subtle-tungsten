package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Category;

/**
 * The fixed ranges of club ids, and the ids of clubs' sides. County, city and town clubs have theirs in
 * {@code clubs.sql}.
 * <p>
 * A side's id is its club's for a men's side and the club's plus {@link #WOMEN} for a women's
 * ({@code docs/womens-cricket.md}), so everything keyed by a club id now takes a women's side unchanged, and a men's
 * side's id is what its club's always was. Men's ids stay below {@link #WOMEN}, which {@link #sideOf} checks.
 */
public final class ClubIds {
    public static final int FIRST_COUNTY = 1;
    public static final int LAST_COUNTY = 52;
    public static final int FIRST_WELSH_COUNTY = 40;
    public static final int FIRST_CITY = 53;
    public static final int LAST_CITY = 70;
    public static final int CARDIFF = 70;
    /** The town clubs, which have only a women's side. */
    public static final int FIRST_TOWN = 71;
    public static final int LAST_TOWN = 77;
    public static final int FIRST_AMATEUR = 1001;
    /** What a women's side's id adds to its club's. A third category would take the next ten thousand. */
    public static final int WOMEN = 10_000;

    private ClubIds() {
    }

    /**
     * @return whether it's a town club's id, a club with only a women's side
     */
    public static boolean isTown(int clubId) {
        return clubId >= FIRST_TOWN && clubId <= LAST_TOWN;
    }

    /**
     * @return whether a county or city club is a Welsh one, so most of its players are
     */
    public static boolean isWelsh(int clubId) {
        return clubId >= FIRST_WELSH_COUNTY && clubId <= LAST_COUNTY || clubId == CARDIFF;
    }

    /**
     * @return the id of the club's side in the category
     * @throws IllegalArgumentException if the club's id is out of the range of club ids
     */
    public static int sideOf(int clubId, Category category) {
        if (clubId < 0 || clubId >= WOMEN) {
            throw new IllegalArgumentException("No club has the id " + clubId);
        }
        return category == Category.WOMEN ? clubId + WOMEN : clubId;
    }

    /**
     * @return the id of the club a side belongs to
     */
    public static int clubOf(int sideId) {
        return sideId % WOMEN;
    }

    /**
     * @return whose side it is
     */
    public static Category categoryOf(int sideId) {
        return sideId >= WOMEN ? Category.WOMEN : Category.MEN;
    }
}
