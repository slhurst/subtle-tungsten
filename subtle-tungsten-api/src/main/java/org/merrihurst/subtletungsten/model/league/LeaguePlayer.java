package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.Category;

import java.util.Objects;

/**
 * A player in a career's world. {@link #athlete} is what their sport makes of them, which the career doesn't look inside.
 * Names are unique within a career, since players are equal by name.
 *
 * @param overseas  whether they count towards the limit of overseas players in an XI
 * @param potential the ceiling, out of 100, that their abilities grow towards
 * @param category  whose game they play, which never changes; a player saved before there were women's sides reads as
 *                  a man
 * @param acclaim   how much the awards of recent seasons add to what they're worth and ask, from 0 to
 *                  {@value #MOST_ACCLAIM}; 0 for most, and for a player saved before there were awards
 */
public record LeaguePlayer(int id, Athlete athlete, int age, String nationality, boolean overseas, int potential,
                           Category category, int acclaim) {
    /** The most acclaim a player can have. */
    public static final int MOST_ACCLAIM = 15;

    public LeaguePlayer {
        Objects.requireNonNull(athlete, "athlete");
        Objects.requireNonNull(nationality, "nationality");
        category = category == null ? Category.MEN : category;
    }

    /**
     * A player no award has been given to.
     */
    public LeaguePlayer(int id, Athlete athlete, int age, String nationality, boolean overseas, int potential,
                        Category category) {
        this(id, athlete, age, nationality, overseas, potential, category, 0);
    }

    /**
     * @return the player's name, unique within a career
     */
    public String name() {
        return athlete.name();
    }

    public LeaguePlayer withAcclaim(int newAcclaim) {
        return new LeaguePlayer(id, athlete, age, nationality, overseas, potential, category,
                Math.clamp(newAcclaim, 0, MOST_ACCLAIM));
    }

    /**
     * A man.
     */
    public LeaguePlayer(int id, Athlete athlete, int age, String nationality, boolean overseas, int potential) {
        this(id, athlete, age, nationality, overseas, potential, Category.MEN);
    }
}
