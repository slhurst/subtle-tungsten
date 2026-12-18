package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

/**
 * How the years treat each sort of cricket. Fast bowling asks most of the body, so it goes first and ends careers
 * soonest; spin and keeping rest on craft, and last longest.
 * <p>
 * Each of a player's disciplines declines at its own rate ({@link #batting}, {@link #bowling}), while when they retire
 * follows the one their body answers to ({@link #of}). Both go by what the player can do rather than by a named role,
 * so that an all-rounder of any kind needs no rule of their own. The two can differ: a fast-bowling all-rounder retires
 * as early as a quick, while their batting fades as slowly as any batter's.
 */
public enum Ageing {
    QUICK(27, 0.9, 31, 41),
    MEDIUM_PACER(29, 0.7, 32, 42),
    BATTER(30, 0.55, 33, 43),
    KEEPER(31, 0.45, 34, 43),
    SPINNER(32, 0.45, 34, 44);

    /** How far a player's bowling may trail their batting and still be work that their body answers to. */
    static final int ALL_ROUNDER_MARGIN = 10;

    private final int peak;
    private final double decline;
    private final int retiringFrom;
    private final int retiredBy;

    Ageing(int peak, double decline, int retiringFrom, int retiredBy) {
        this.peak = peak;
        this.decline = decline;
        this.retiringFrom = retiringFrom;
        this.retiredBy = retiredBy;
    }

    /**
     * @return the last age at which they're still getting better
     */
    public int peak() {
        return peak;
    }

    /**
     * @return the rating points lost a year for each year past the peak
     */
    double decline() {
        return decline;
    }

    /**
     * @return the age from which they might give the game up
     */
    public int retiringFrom() {
        return retiringFrom;
    }

    /**
     * @return the age by which they all have
     */
    int retiredBy() {
        return retiredBy;
    }

    /**
     * @return how the player's body ages, which is by their bowling if they do enough of it to count
     */
    public static Ageing of(Player player) {
        if (player.wicketkeeper()) {
            return KEEPER;
        }
        return player.bowlingAttributes().overallRating()
                >= player.battingAttributes().overallRating() - ALL_ROUNDER_MARGIN ? bowling(player) : BATTER;
    }

    /**
     * @return how the player's batting ages
     */
    static Ageing batting(Player player) {
        return player.wicketkeeper() ? KEEPER : BATTER;
    }

    /**
     * @return how the player's bowling ages, however much of it they do
     */
    static Ageing bowling(Player player) {
        BowlingStyle style = player.bowlingAttributes().style();
        return switch (style) {
            case FAST, FAST_MEDIUM, MEDIUM_FAST -> QUICK;
            case MEDIUM -> MEDIUM_PACER;
            case FINGER_SPIN, WRIST_SPIN -> SPINNER;
        };
    }
}
