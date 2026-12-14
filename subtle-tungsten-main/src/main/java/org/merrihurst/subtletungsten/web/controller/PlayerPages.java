package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.market.MarketRules;
import org.merrihurst.subtletungsten.league.market.Role;
import org.merrihurst.subtletungsten.league.squad.Ageing;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * What the squad and market pages say about a player alike.
 */
final class PlayerPages {

    private PlayerPages() {
    }

    /**
     * A week to choose, as the last of a loan.
     */
    record WeekChoice(int week, String label, boolean last) {
    }

    /** How many years up to their peak a player counts as in their prime. */
    private static final int PRIME_YEARS = 4;

    /**
     * Who a player is and how good, as the squad and market pages describe them.
     *
     * @param keeping how well he keeps wicket, or {@code null} if he isn't a wicketkeeper, since everyone has a
     *                keeping rating but only a keeper's means anything to a club
     */
    record Profile(String name, String playingRole, int age, String nationality, boolean overseas, int ability,
                   int batting, int bowling, String bowlingType, boolean keeper, Integer keeping, int potential,
                   String stage) implements PageModel.Part {
    }

    static Profile profile(LeaguePlayer league, int ability) {
        Player player = league.player();
        return new Profile(player.name(), MarketController.roleLabel(Role.of(player)), league.age(), league.nationality(), league.overseas(), ability,
                player.battingAttributes().overallRating(), player.bowlingAttributes().overallRating(),
                player.bowlingAttributes().bowlingType(), player.wicketkeeper(), keeping(player), league.potential(),
                stage(league));
    }

    /**
     * Where a player stands in their career, so that the user can see decline and retirement coming.
     */
    static String stage(LeaguePlayer player) {
        Ageing ageing = Ageing.of(player.player());
        if (player.age() >= ageing.retiringFrom()) {
            return "In the twilight of their career: they may retire in any winter";
        }
        if (player.age() > ageing.peak()) {
            return "Past their peak, and likely to decline";
        }
        return player.age() >= ageing.peak() - PRIME_YEARS ? "In their prime" : "Still developing";
    }

    /**
     * @return how well the player keeps wicket, if he's a wicketkeeper
     */
    static Integer keeping(Player player) {
        return player.wicketkeeper() ? player.fielding().keeping() : null;
    }

    /**
     * @return the weeks a loan started now could run to, the end of the season last
     */
    static List<WeekChoice> weeks(Career career) {
        List<WeekChoice> weeks = new ArrayList<>();
        for (int week = Math.max(1, career.week()); week <= MarketRules.SEASON_WEEKS; week++) {
            boolean last = week == MarketRules.SEASON_WEEKS;
            weeks.add(new WeekChoice(week, last ? "the end of the season" : "week " + week, last));
        }
        return weeks;
    }
}
