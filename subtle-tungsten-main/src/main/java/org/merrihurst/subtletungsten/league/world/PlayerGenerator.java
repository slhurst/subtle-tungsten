package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Makes up one player at a time: a squad's, or a youngster in a club's youth intake.
 */
@Component
public final class PlayerGenerator {
    private static final int YOUNGEST = 16;
    private static final int OLDEST_YOUTH = 19;
    /** The age by which players reach their strength, and the last at which they keep it. */
    private static final int PRIME_FROM = 25;
    private static final int PRIME_TO = 32;

    private final Names names = Names.load();

    /**
     * @param taken the names of the career's players, which the new one is added to
     */
    public LeaguePlayer generate(int id, PlayerBrief brief, Set<String> taken, RandomGenerator random) {
        return generate(id, brief, Category.MEN, taken, random);
    }

    /**
     * As {@link #generate(int, PlayerBrief, Set, RandomGenerator)}, for the category's game. A woman's ratings are
     * judged against women's cricket as a man's are against men's, so only her name and her speed differ, and she's
     * drawn with exactly the numbers a man would be.
     */
    public LeaguePlayer generate(int id, PlayerBrief brief, Category category, Set<String> taken,
                                 RandomGenerator random) {
        String name = names.next(brief.nationality(), brief.region(), category, taken, random);
        int age = brief.age();
        int level = rating(brief.strength() - decline(age), 4, random);
        PlayerRole role = brief.role();

        boolean bats = role == PlayerRole.BATTER || role == PlayerRole.WICKETKEEPER || role == PlayerRole.ALL_ROUNDER;
        boolean bowls = role == PlayerRole.PACE_BOWLER || role == PlayerRole.SPINNER || role == PlayerRole.ALL_ROUNDER;
        int batting = switch (role) {
            case BATTER -> level;
            case WICKETKEEPER -> rating(level - 5, 4, random);
            case ALL_ROUNDER -> rating(level - 3, 4, random);
            case PACE_BOWLER, SPINNER -> rating(level * 0.45, 8, random);
        };
        int bowling = switch (role) {
            case PACE_BOWLER, SPINNER -> level;
            case ALL_ROUNDER -> rating(level - 3, 4, random);
            case BATTER -> rating(level * 0.25, 7, random);
            case WICKETKEEPER -> Draws.between(1, 5, random);
        };

        Player player = new Player(name, battingAttributes(batting, bats, random),
                bowlingAttributes(bowling, role, bowls, category, random), role == PlayerRole.WICKETKEEPER, 0,
                fielding(level, age, role == PlayerRole.WICKETKEEPER, random));
        int ability = ability(player);
        // The finer attributes are derived, not drawn, so the world draws just what it did before they existed
        return FinerAttributes.of(new LeaguePlayer(id, new Cricketer(player), age, brief.nationality().label(),
                brief.nationality().overseas(), Math.min(100, ability + headroom(age, random)), category));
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
     * @return how good a player is at what they're best at, out of 100: batting or bowling, or for a keeper the mean of
     * batting and keeping. It's what {@link LeaguePlayer#potential()} is the ceiling of
     */
    public static int ability(Player player) {
        int batting = player.battingAttributes().overallRating();
        return player.wicketkeeper()
                ? (batting + player.fielding().keeping()) / 2
                : Math.max(batting, player.bowlingAttributes().overallRating());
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

    private static BattingAttributes battingAttributes(int batting, boolean specialist, RandomGenerator random) {
        BattingHand hand = random.nextDouble() < 0.25 ? BattingHand.LEFT : BattingHand.RIGHT;
        // As in the static data, only those picked to bat have specific abilities and traits of their own
        if (!specialist) {
            return new BattingAttributes(batting, hand);
        }
        return new BattingAttributes(batting, rating(batting, 6, random), rating(batting, 6, random),
                rating(batting, 6, random), rating(batting, 6, random), hand, rating(batting, 9, random),
                rating(batting, 9, random), rating(batting, 9, random));
    }

    private static BowlingAttributes bowlingAttributes(int bowling, PlayerRole role, boolean specialist,
                                                       Category category, RandomGenerator random) {
        BowlingArm arm = random.nextDouble() < 0.18 ? BowlingArm.LEFT : BowlingArm.RIGHT;
        BowlingStyle style = switch (role) {
            case PACE_BOWLER -> pace(random);
            case SPINNER -> spin(random);
            case ALL_ROUNDER -> random.nextDouble() < 0.7 ? pace(random) : spin(random);
            case BATTER, WICKETKEEPER -> random.nextBoolean() ? BowlingStyle.MEDIUM : spin(random);
        };
        if (!specialist) {
            return new BowlingAttributes(bowling, arm, style, style.typicalSpeedInMph(category));
        }
        // Quicker the better they are, a little: a village's fast bowler isn't a Test one
        int speed = style.isSpin()
                ? Draws.around(style.typicalSpeedInMph(category), 2, random)
                : Draws.around(style.typicalSpeedInMph(category) + (bowling - 65) / 8.0, 2, random);
        double lean = 8 * random.nextGaussian();
        return new BowlingAttributes(bowling, arm, style, speed, rating(bowling + lean, 2, random),
                rating(bowling - lean, 4, random));
    }

    private static BowlingStyle pace(RandomGenerator random) {
        int draw = random.nextInt(20);
        return draw < 3 ? BowlingStyle.FAST
                : draw < 10 ? BowlingStyle.FAST_MEDIUM
                : draw < 16 ? BowlingStyle.MEDIUM_FAST
                : BowlingStyle.MEDIUM;
    }

    private static BowlingStyle spin(RandomGenerator random) {
        return random.nextDouble() < 0.65 ? BowlingStyle.FINGER_SPIN : BowlingStyle.WRIST_SPIN;
    }

    private static FieldingAttributes fielding(int level, int age, boolean keeper, RandomGenerator random) {
        double usual = 32 + level * 0.45;
        int catching = rating(usual, 8, random);
        int speed = rating(usual - 2 * Math.max(0, age - 31), 8, random);
        int keeping = keeper ? rating(level + 4, 5, random) : 0;
        return new FieldingAttributes(catching, keeping, speed);
    }

    private static int rating(double mean, double deviation, RandomGenerator random) {
        return Math.clamp(Draws.around(mean, deviation, random), 1, 99);
    }
}
