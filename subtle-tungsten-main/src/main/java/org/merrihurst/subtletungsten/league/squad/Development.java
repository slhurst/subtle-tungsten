package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.random.RandomGenerator;

/**
 * What a winter does to a player: they grow towards their potential, or away from it with age, and in the end retire.
 */
public final class Development {
    /** The share of the gap to their potential that a young, well coached regular closes in a winter. */
    static final double GROWTH = 0.25;

    /** Growth slows from this age. */
    static final int PROMISING_UNTIL = 23;

    /** Appearances that count as a full season's cricket. */
    static final int FULL_SEASON = 24;

    /** How much slower a semi-professional grows, training less. */
    static final double PART_TIME = 0.6;

    /** The luck of a winter, as a standard deviation in rating points. */
    static final double SPREAD = 1.5;

    /** How far above their other discipline a player can get in one winter. */
    static final int SECONDARY_ROOM = 3;

    static final int FIELDING_PEAK = 28;

    static final int RETIREMENT_FROM = 32;
    static final int RETIRED_BY = 43;

    private Development() {
    }

    static int peakAge(PlayerType type) {
        return switch (type) {
            case QUICK -> 27;
            case MEDIUM_PACER -> 29;
            case BATTER -> 30;
            case SPINNER -> 31;
        };
    }

    /**
     * @return the rating points lost a year for each year past the peak
     */
    static double decline(PlayerType type) {
        return switch (type) {
            case QUICK -> 0.9;
            case MEDIUM_PACER -> 0.7;
            case BATTER -> 0.55;
            case SPINNER -> 0.45;
        };
    }

    /**
     * @param appearances the fixtures they played in the season just gone
     * @param facilities  the club's, from 1 to 5, as its pavilion's standard
     * @param fullTime    whether they're a professional
     * @return the player a year older, with their abilities moved
     */
    public static LeaguePlayer winter(LeaguePlayer player, int appearances, int facilities, boolean fullTime,
                                      RandomGenerator random) {
        Player before = player.player();
        PlayerType type = PlayerType.of(before);
        int age = player.age() + 1;
        double coaching = (0.6 + 0.4 * Math.min(1, (double) appearances / FULL_SEASON))
                * (0.85 + 0.075 * (Math.clamp(facilities, 1, 5) - 1))
                * (fullTime ? 1 : PART_TIME);

        BattingAttributes batting = before.battingAttributes();
        BowlingAttributes bowling = before.bowlingAttributes();
        boolean bowler = type.bowls();
        // Potential is for the main discipline; the other only creeps on
        int battingPotential = bowler ? Math.min(player.potential(), batting.overallRating() + SECONDARY_ROOM)
                : player.potential();
        int bowlingPotential = bowler ? player.potential()
                : Math.min(player.potential(), bowling.overallRating() + SECONDARY_ROOM);
        int battingChange = change(batting.overallRating(), battingPotential, age,
                peakAge(PlayerType.BATTER), decline(PlayerType.BATTER), coaching, random);
        PlayerType bowlingType = bowler ? type : PlayerType.of(new Player(before.name(), new BattingAttributes(0),
                bowling));
        int bowlingChange = change(bowling.overallRating(), bowlingPotential, age, peakAge(bowlingType),
                decline(bowlingType), coaching, random);
        FieldingAttributes fielding = before.fielding();
        int fieldingChange = change(fielding.fielding(), Math.max(player.potential(), fielding.fielding()), age,
                FIELDING_PEAK, 0.6, coaching / 2, random);
        int keepingChange = before.wicketkeeper() ? change(fielding.keeping(),
                Math.max(player.potential(), fielding.keeping()), age, peakAge(PlayerType.BATTER),
                decline(PlayerType.BATTER), coaching, random) : 0;

        BattingAttributes battingAfter = new BattingAttributes(rating(batting.overallRating(), battingChange),
                rating(batting.seamAbility(), battingChange), rating(batting.spinAbility(), battingChange),
                rating(batting.aggressiveAbility(), battingChange), rating(batting.defensiveAbility(), battingChange),
                batting.hand(), rating(batting.runningAbility(), battingChange),
                rating(batting.powerAbility(), battingChange), rating(batting.shortBallAbility(), battingChange));
        // Pace goes with age before skill does
        int speed = bowlingType == PlayerType.QUICK && age > peakAge(bowlingType)
                ? Math.max(BowlingAttributes.MIN_SPEED_IN_MPH, bowling.speedInMph() - random.nextInt(2))
                : bowling.speedInMph();
        BowlingAttributes bowlingAfter = new BowlingAttributes(rating(bowling.overallRating(), bowlingChange),
                bowling.arm(), bowling.style(), speed, rating(bowling.accuracy(), bowlingChange),
                rating(bowling.movement(), bowlingChange));
        FieldingAttributes fieldingAfter = new FieldingAttributes(rating(fielding.fielding(), fieldingChange),
                rating(fielding.keeping(), keepingChange), rating(fielding.speed(), Math.min(0, fieldingChange)));
        // Form is carried in PlayerCondition, so a player comes out of the winter with none
        Player after = new Player(before.name(), battingAfter, bowlingAfter, before.wicketkeeper(), 0,
                fieldingAfter);
        return new LeaguePlayer(player.id(), after, age, player.nationality(), player.overseas(), player.potential());
    }

    private static int change(int rating, int potential, int age, int peak, double decline, double coaching,
                              RandomGenerator random) {
        double change;
        if (age <= peak) {
            double youth = age <= PROMISING_UNTIL ? 1 : 0.5;
            change = Math.max(0, potential - rating) * GROWTH * youth * coaching;
        } else {
            change = -(age - peak) * decline;
        }
        change += random.nextGaussian() * SPREAD * (age <= peak ? coaching : 1);
        // Round by chance, so that slow growth isn't rounded away every year
        int whole = (int) Math.floor(change + random.nextDouble());
        // Luck never takes anyone past their potential
        return Math.min(whole, Math.max(0, potential - rating));
    }

    private static int rating(int before, int change) {
        return Math.clamp((long) before + change, 0, 100);
    }

    /**
     * @return whether the player, as they are after the winter, gives the game up. Nobody does before
     * {@value #RETIREMENT_FROM}, and everybody has by {@value #RETIRED_BY}
     */
    public static boolean retires(LeaguePlayer player, RandomGenerator random) {
        return random.nextDouble() < retirementChance(player);
    }

    static double retirementChance(LeaguePlayer player) {
        PlayerType type = PlayerType.of(player.player());
        // Quick bowlers' bodies give out a couple of years sooner
        int age = player.age() + (type == PlayerType.QUICK ? 2 : 0);
        if (player.age() >= RETIRED_BY) {
            return 1;
        }
        if (age < RETIREMENT_FROM) {
            return 0;
        }
        int ability = Math.max(player.player().battingAttributes().overallRating(),
                player.player().bowlingAttributes().overallRating());
        double chance = (age - RETIREMENT_FROM + 1) * 0.06 + Math.max(0, 55 - ability) * 0.01;
        return Math.min(1, chance);
    }
}
