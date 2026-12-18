package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Athlete;

import java.util.random.RandomGenerator;

/**
 * A sport's way of making up a new player's attributes. The world decides who a player is (their name, age, nationality
 * and how good they're meant to be) and how much better they may become; only the sport knows what attributes a player
 * of the brief's role and level has (see {@code docs/sports-framework.md}).
 */
public interface AthleteGenerator {

    /**
     * Draws the athlete from the generator given, after the world has drawn the player's name and level, and before it
     * draws their headroom, so a sport must draw the same numbers in the same order each time.
     *
     * @param id    the player's id in the career, which a sport may derive attributes from without drawing
     * @param level how good the player is now at what they're best at, out of 100, as the brief's strength less what
     *              their age takes off
     */
    Athlete athlete(int id, String name, PlayerBrief brief, int level, Category category, RandomGenerator random);

    /**
     * @return how good the athlete is at what they're best at, out of 100, which a player's potential is the ceiling
     * of. It needn't be {@link Athlete#ability}, which is how the market sees the whole player
     */
    int mainAbility(Athlete athlete);
}
