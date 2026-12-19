package org.merrihurst.career.world;

import org.merrihurst.career.model.Athlete;
import org.merrihurst.career.model.Category;

import java.util.List;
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

    /**
     * @return the roles every club's roster has, whatever its size, its specialists first. A roster is made up of more
     * players than this, so there's always one past the {@link #specialists} to be the roster's star
     */
    List<Role> roster();

    /**
     * @return how big a club's roster at the standard is made, and how many of it from overseas: never fewer than the
     * {@link #roster} and one more, nor more from overseas than there are players past its {@link #specialists}
     */
    RosterSize rosterSize(Standard standard);

    /**
     * @return how many of the {@link #roster} come first as specialists, whom a club keeps home-grown and never makes
     * its star, as cricket's two wicketkeepers
     */
    int specialists();

    /**
     * Draws the role of a player a roster takes on beyond the {@link #roster}, in the proportions a squad wants more of.
     */
    Role filling(RandomGenerator random);

    /**
     * Draws the role of a player a club's youth system turns out, or of a stopgap, in a squad's proportions.
     */
    Role youngster(RandomGenerator random);

    /**
     * @return the role of a player a side can't be without, which a club short of one signs a stopgap for, as a
     * wicketkeeper
     */
    Role specialist();
}
