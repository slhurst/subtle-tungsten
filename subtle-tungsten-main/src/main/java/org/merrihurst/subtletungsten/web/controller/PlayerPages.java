package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.market.MarketRules;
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

    /**
     * Who a player is and how good, as the squad and market pages describe them.
     */
    record Profile(String name, int age, String nationality, boolean overseas, int ability, int batting, int bowling,
                   String bowlingType, boolean keeper, int potential) implements PageModel.Part {
    }

    static Profile profile(LeaguePlayer league, int ability) {
        Player player = league.player();
        return new Profile(player.name(), league.age(), league.nationality(), league.overseas(), ability,
                player.battingAttributes().overallRating(), player.bowlingAttributes().overallRating(),
                player.bowlingAttributes().bowlingType(), player.wicketkeeper(), league.potential());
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
