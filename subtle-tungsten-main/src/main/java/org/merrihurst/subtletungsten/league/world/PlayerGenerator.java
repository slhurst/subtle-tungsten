package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Athlete;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Makes up one player at a time: a squad's, or a youngster in a club's youth intake. Who they are and how good they're
 * meant to be is the world's; their attributes are their sport's ({@link AthleteGenerator}).
 */
@Component
public final class PlayerGenerator {
    private static final int YOUNGEST = 16;
    private static final int OLDEST_YOUTH = 19;
    /** The age by which players reach their strength, and the last at which they keep it. */
    private static final int PRIME_FROM = 25;
    private static final int PRIME_TO = 32;

    private final Names names = Names.load();
    private final AthleteGenerator athletes;

    public PlayerGenerator(AthleteGenerator athletes) {
        this.athletes = athletes;
    }

    /**
     * @param taken the names of the career's players, which the new one is added to
     */
    public LeaguePlayer generate(int id, PlayerBrief brief, Set<String> taken, RandomGenerator random) {
        return generate(id, brief, Category.MEN, taken, random);
    }

    /**
     * As {@link #generate(int, PlayerBrief, Set, RandomGenerator)}, for the category's game. A woman is drawn with
     * exactly the numbers a man would be, so only her name, and what her sport makes of the category, differ.
     */
    public LeaguePlayer generate(int id, PlayerBrief brief, Category category, Set<String> taken,
                                 RandomGenerator random) {
        String name = names.next(brief.nationality(), brief.region(), category, taken, random);
        int age = brief.age();
        int level = rating(brief.strength() - decline(age), 4, random);
        Athlete athlete = athletes.athlete(id, name, brief, level, category, random);
        return new LeaguePlayer(id, athlete, age, brief.nationality().label(), brief.nationality().overseas(),
                Math.min(100, athletes.mainAbility(athlete) + headroom(age, random)), category);
    }

    /**
     * A home-grown youngster, much weaker than they may become.
     *
     * @param welsh    whether the club is a Welsh one
     * @param strength as for {@link PlayerBrief#strength()}, usually the strength of the club's division
     * @param taken    the names of the career's players, which the new one is added to
     */
    public LeaguePlayer youth(int id, Region region, boolean welsh, int strength, Set<String> taken,
                              RandomGenerator random) {
        PlayerRole role = randomRole(random);
        Nationality nationality = Nationality.home(welsh);
        int age = Draws.between(YOUNGEST, OLDEST_YOUTH, random);
        return generate(id, new PlayerBrief(role, nationality, region, age,
                Draws.around(strength, 8, random)), taken, random);
    }

    /**
     * @return the sort of player a club's youth system turns out, in the proportions of a squad
     */
    static PlayerRole randomRole(RandomGenerator random) {
        int draw = random.nextInt(20);
        return draw < 7 ? PlayerRole.BATTER
                : draw < 9 ? PlayerRole.WICKETKEEPER
                : draw < 12 ? PlayerRole.ALL_ROUNDER
                : draw < 17 ? PlayerRole.PACE_BOWLER
                : PlayerRole.SPINNER;
    }

    /**
     * @return the strength to ask for in a {@link PlayerBrief} so that a player of the age comes out at about the
     * ability, which takes back what {@code generate} takes off for being short of their prime or past it
     */
    static int strengthFor(int ability, int age) {
        return ability + decline(age);
    }

    private static int decline(int age) {
        return 2 * (Math.max(0, PRIME_FROM - age) + Math.max(0, age - PRIME_TO));
    }

    /**
     * @return how good the player is at what they're best at, out of 100, as their sport has it: what
     * {@link LeaguePlayer#potential()} is the ceiling of
     */
    public int mainAbility(LeaguePlayer player) {
        return athletes.mainAbility(player.athlete());
    }

    private static int headroom(int age, RandomGenerator random) {
        if (age <= 21) {
            return Draws.between(8, 24, random);
        }
        if (age <= 24) {
            return Draws.between(4, 14, random);
        }
        return age <= 28 ? Draws.between(0, 6, random) : 0;
    }

    private static int rating(double mean, double deviation, RandomGenerator random) {
        return Math.clamp(Draws.around(mean, deviation, random), 1, 99);
    }
}
