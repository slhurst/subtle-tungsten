package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;

/**
 * What players are worth and what they ask to be paid. Both are measured against the typical ability of a division, so
 * that they stay level however strong the generated players are.
 */
public final class PlayerValuation {
    private static final double FEE_PER_WAGE = 1.5;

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
     * @return the average wage a year in a division, in pounds
     */
    public static long averageWage(Division division) {
        return switch (division) {
            case ONE -> 400_000;
            case TWO -> 150_000;
            case THREE -> 70_000;
            case FOUR -> 40_000;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 8_000;
        };
    }

    /**
     * @param typical     the typical ability in the division
     * @return the wage a year that a player asks of a club in it
     */
    public static long wage(LeaguePlayer player, Division division, double typical) {
        double quality = Math.clamp(Math.pow(2, (ability(player.player()) - typical) / 10), 0.4, 4);
        double age = player.age() <= 20 ? 0.6 : player.age() >= 34 ? 0.8 : 1;
        return roundToHundred(averageWage(division) * quality * age);
    }

    /**
     * @param seller      the division of the club holding the contract
     * @param typical     the typical ability in it
     * @param seasonsLeft the seasons the contract has to run after this one
     * @return the player's transfer value in pounds
     */
    public static long value(LeaguePlayer player, Division seller, double typical, int seasonsLeft) {
        int ability = ability(player.player());
        double quality = Math.min(32, Math.pow(2, (ability - typical) / 8));
        int age = player.age();
        double ageFactor = age <= 21 ? 1.3 : age <= 24 ? 1.2 : age <= 29 ? 1 : age <= 31 ? 0.75 : age <= 33 ? 0.5 : 0.3;
        double promise = age <= 25 ? 1 + Math.max(0, player.potential() - ability) / 50.0 : 1;
        double contract = seasonsLeft <= 0 ? 0.4 : seasonsLeft == 1 ? 0.8 : 1;
        return roundToHundred(averageWage(seller) * FEE_PER_WAGE * quality * ageFactor * promise * contract);
    }

    static long roundToHundred(double pounds) {
        return Math.round(pounds / 100) * 100;
    }
}
