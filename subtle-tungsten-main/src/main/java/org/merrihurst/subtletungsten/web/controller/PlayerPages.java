package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.market.MarketRules;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
     * @return the player's description for the page's model
     */
    static Map<String, Object> profile(LeaguePlayer league, int ability) {
        Player player = league.player();
        return Map.of("name", player.name(), "age", league.age(), "nationality", league.nationality(),
                "overseas", league.overseas(), "ability", ability,
                "batting", player.battingAttributes().overallRating(),
                "bowling", player.bowlingAttributes().overallRating(),
                "bowlingType", player.bowlingAttributes().bowlingType(), "keeper", player.wicketkeeper(),
                "potential", league.potential());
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
