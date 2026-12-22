package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.Athlete;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.world.AthleteGenerator;
import org.merrihurst.career.world.Draws;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.Role;
import org.merrihurst.career.world.RosterSize;
import org.merrihurst.career.world.Standard;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Cricket's {@link AthleteGenerator}: a cricketer whose batting, bowling and fielding suit their role, with the finer
 * attributes derived from their id ({@link FinerAttributes}), so that the world draws just what it did before those
 * existed. A woman's ratings are judged against women's cricket as a man's are against men's, so only her bowling speed
 * differs, and she's drawn with exactly the numbers a man would be. It holds nothing, so one serves every career.
 */
@Component
public final class CricketAthletes implements AthleteGenerator {

    /** For tests and for callers outside Spring, which has its own; it holds nothing, so either serves. */
    public static final CricketAthletes INSTANCE = new CricketAthletes();

    @Override
    public Athlete athlete(int id, String name, PlayerBrief brief, int level, Category category,
                           RandomGenerator random) {
        if (!(brief.role() instanceof PlayerRole role)) {
            throw new IllegalArgumentException("Cricket can't make up a player for " + brief.role());
        }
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
                fielding(level, brief.age(), role == PlayerRole.WICKETKEEPER, random));
        // The finer attributes leave every overall rating and the keeping as they were, so the main ability the world
        // reads for the potential is what it was before they existed. The preference for where they bat goes by them,
        // composure included, so it's derived once they're there
        Player finer = FinerAttributes.of(id, player);
        return new Cricketer(finer.withPreference(BattingPreferences.of(id, finer)));
    }

    @Override
    public int mainAbility(Athlete athlete) {
        if (athlete instanceof Cricketer cricketer) {
            return mainAbility(cricketer.player());
        }
        throw new IllegalArgumentException(athlete.name() + " isn't a cricketer but a "
                + athlete.getClass().getSimpleName());
    }

    /**
     * @return how good a player is at what they're best at, out of 100: batting or bowling, or for a keeper the mean of
     * batting and keeping
     */
    public static int mainAbility(Player player) {
        int batting = player.battingAttributes().overallRating();
        return player.wicketkeeper()
                ? (batting + player.fielding().keeping()) / 2
                : Math.max(batting, player.bowlingAttributes().overallRating());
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

    /**
     * Two keepers, seven batters, two all-rounders, five quicks and two spinners.
     */
    private static final List<Role> ROSTER = roster(2, 7, 2, 5, 2);

    private static List<Role> roster(int keepers, int batters, int allRounders, int quicks, int spinners) {
        List<Role> roles = new ArrayList<>();
        roles.addAll(Collections.nCopies(keepers, PlayerRole.WICKETKEEPER));
        roles.addAll(Collections.nCopies(batters, PlayerRole.BATTER));
        roles.addAll(Collections.nCopies(allRounders, PlayerRole.ALL_ROUNDER));
        roles.addAll(Collections.nCopies(quicks, PlayerRole.PACE_BOWLER));
        roles.addAll(Collections.nCopies(spinners, PlayerRole.SPINNER));
        return List.copyOf(roles);
    }

    @Override
    public List<Role> roster() {
        return ROSTER;
    }

    /**
     * A county squad of two dozen or so, the bigger the higher it plays, with a few overseas players in the top
     * divisions and fewer below.
     */
    @Override
    public RosterSize rosterSize(Standard standard) {
        return switch (standard) {
            case DIVISION_ONE -> new RosterSize(24, 28, 3, 4);
            case DIVISION_TWO -> new RosterSize(22, 26, 2, 4);
            case DIVISION_THREE -> new RosterSize(21, 25, 2, 3);
            case DIVISION_FOUR -> new RosterSize(20, 24, 1, 3);
            case NATIONAL -> new RosterSize(18, 22, 0, 2);
            case AMATEUR -> new RosterSize(18, 20, 0, 1);
        };
    }

    @Override
    public int specialists() {
        return 2;
    }

    @Override
    public Role filling(RandomGenerator random) {
        int draw = random.nextInt(20);
        return draw < 8 ? PlayerRole.BATTER
                : draw < 14 ? PlayerRole.PACE_BOWLER
                : draw < 17 ? PlayerRole.SPINNER
                : PlayerRole.ALL_ROUNDER;
    }

    @Override
    public Role youngster(RandomGenerator random) {
        int draw = random.nextInt(20);
        return draw < 7 ? PlayerRole.BATTER
                : draw < 9 ? PlayerRole.WICKETKEEPER
                : draw < 12 ? PlayerRole.ALL_ROUNDER
                : draw < 17 ? PlayerRole.PACE_BOWLER
                : PlayerRole.SPINNER;
    }

    @Override
    public Role specialist() {
        return PlayerRole.WICKETKEEPER;
    }
}
