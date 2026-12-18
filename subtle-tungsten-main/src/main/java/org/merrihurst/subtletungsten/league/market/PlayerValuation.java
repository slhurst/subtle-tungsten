package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.SplittableRandom;

/**
 * What players are worth and what they ask to be paid. Both are measured against the typical ability of a division, so
 * that they stay level however strong the generated players are.
 */
public final class PlayerValuation {
    private static final double FEE_PER_WAGE = 1.5;
    /** Every ten points of ability above the division's typical player doubles a wage, up to this many points... */
    private static final double STAR_FROM = 5;
    /**
     * ...and past them each point adds more than the last, twice as much this many points further on, so that the best
     * players cost far more than the merely good. Wages were too flat at the top for the clubs' money: the rich banked
     * what the best players would have cost.
     */
    private static final double STAR_STEEPENING = 10;
    /** Past this many times the average, each further point of ability adds less to a wage... */
    private static final double STAR_KNEE = 6;
    /** ...and it never reaches this many, so that the best don't all ask one figure. */
    private static final double STAR_LIMIT = 16;
    /** How far either side of the going rate a player's own idea of their worth can be. */
    private static final double WAGE_SPREAD = 0.15;
    private static final long WAGE_SALT = 0x9E3779B97F4A7C15L;
    /**
     * The most points of ability a captain is worth over their own game: as many as the best captain's management
     * lifts each of the rest of their side by. It's modest, about 7% on a wage and 9% on a fee for each point, because only one
     * player in a side captains, and a captain lifts the others by no more than a day's form.
     */
    static final double CAPTAINCY_POINTS = CaptaincyAttributes.MANAGEMENT_POINTS;

    private PlayerValuation() {
    }

    /**
     * @return the player's overall ability out of 100: their stronger discipline, with something for the other
     */
    public static int ability(Player player) {
        int batting = player.battingAttributes().overallRating();
        int bowling = player.bowlingAttributes().overallRating();
        int ability = Math.max(batting, bowling) + Math.max(0, Math.min(batting, bowling) - 40) / 4;
        if (player.wicketkeeper()) {
            ability = Math.max(ability, (batting + player.fielding().keeping()) / 2);
        }
        return Math.min(100, ability);
    }

    /**
     * @return the points of ability the player's captaincy adds to their worth, from their
     * {@linkplain Team#captaincyScore captaincy as the selectors measure it}: none for an average captain or a worse
     * one, whom nobody would make captain, nor for anyone whose captaincy nobody has rated, and rising evenly to
     * {@link #CAPTAINCY_POINTS} for the best
     */
    public static double captaincyPoints(Player player) {
        return pointsForCaptaincyScore(Team.captaincyScore(player));
    }

    /**
     * @param score how well a player would captain on {@link Team#captaincyScore}'s scale (management plus tactics plus
     *              the composure gap, {@link Team#AVERAGE_CAPTAINCY} for an average captain), as it is or as a club
     *              judges it
     * @return the points of ability that captaincy adds to the player's worth, as {@link #captaincyPoints(Player)}
     */
    static double pointsForCaptaincyScore(int score) {
        int average = Team.AVERAGE_CAPTAINCY;
        return Math.clamp((score - average) / (double) average, 0, 1) * CAPTAINCY_POINTS;
    }

    /**
     * @return what the player is worth to a side, in points of ability: their ability and their captaincy. A player
     * who's no better than an average captain is worth their ability, exactly
     */
    public static double worth(Player player) {
        return ability(player) + captaincyPoints(player);
    }

    /**
     * @return the average wage a year in a division, in pounds
     */
    public static long averageWage(Division division) {
        return switch (division) {
            case ONE -> 400_000;
            case TWO -> 150_000;
            case THREE -> 70_000;
            case FOUR -> 40_000;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 8_000;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> averageWage(division.standing());
        };
    }

    /**
     * @param typical     the typical ability in the division
     * @return the wage a year that a player asks of a club in it, which is a little more or less than another just as
     * good would ask
     */
    public static long wage(LeaguePlayer player, Division division, double typical) {
        double above = worth(Cricketer.player(player)) - typical;
        double beyond = Math.max(0, above - STAR_FROM);
        double quality = tapered(Math.max(0.4, Math.pow(2, above / 10 + beyond * beyond / (20 * STAR_STEEPENING))));
        double age = player.age() <= 20 ? 0.6 : player.age() >= 34 ? 0.8 : 1;
        double own = 1 + WAGE_SPREAD * (2 * temperament(player, WAGE_SALT) - 1);
        return roundToHundred(averageWage(division) * quality * age * own * (1 + player.acclaim() / 100.0));
    }

    private static double tapered(double quality) {
        double room = STAR_LIMIT - STAR_KNEE;
        return quality <= STAR_KNEE ? quality : STAR_LIMIT - room * Math.exp((STAR_KNEE - quality) / room);
    }

    /**
     * A trait of the player's own, from 0 to 1, which is the same every time it's asked for and so need not be saved.
     * It draws from a generator of its own, seeded by who the player is, and {@code salt} says which trait is wanted.
     */
    static double temperament(LeaguePlayer player, long salt) {
        return new SplittableRandom((player.id() * 31L + player.name().hashCode()) * 0x2545F4914F6CDD1DL ^ salt)
                .nextDouble();
    }

    /**
     * @param seller      the division of the club holding the contract
     * @param typical     the typical ability in it
     * @param seasonsLeft the seasons the contract has to run after this one
     * @return the player's transfer value in pounds
     */
    public static long value(LeaguePlayer player, Division seller, double typical, int seasonsLeft) {
        // Ability, not worth, for promise: potential is the ability a player may reach, so their room to grow is measured
        // from their ability, and a captain's worth mustn't shrink it. Only quality counts their captaincy
        int ability = ability(Cricketer.player(player));
        double quality = Math.min(32, Math.pow(2, (worth(Cricketer.player(player)) - typical) / 8));
        int age = player.age();
        double ageFactor = age <= 21 ? 1.3 : age <= 24 ? 1.2 : age <= 29 ? 1 : age <= 31 ? 0.75 : age <= 33 ? 0.5 : 0.3;
        double promise = age <= 25 ? 1 + Math.max(0, player.potential() - ability) / 50.0 : 1;
        double contract = seasonsLeft <= 0 ? 0.4 : seasonsLeft == 1 ? 0.8 : 1;
        return roundToHundred(averageWage(seller) * FEE_PER_WAGE * quality * ageFactor * promise * contract
                * (1 + player.acclaim() / 50.0));
    }

    /**
     * @return what a youngster brought up from a club's academy is paid in the division
     */
    public static long youthWage(Division division) {
        return roundToHundred(averageWage(division) * MarketRules.YOUTH_WAGE);
    }

    static long roundToHundred(double pounds) {
        return Math.round(pounds / 100) * 100;
    }
}
