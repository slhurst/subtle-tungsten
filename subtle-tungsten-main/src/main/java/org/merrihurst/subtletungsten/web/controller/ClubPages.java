package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the hub says about the user's squad and market business, which the squad and market pages deal with.
 */
final class ClubPages {

    private ClubPages() {
    }

    /**
     * Adds what the user's club has waiting on it to the hub's model: bids to answer, contracts running out and the
     * transfer window.
     */
    static void putBusiness(Map<String, Object> model, Career career, Clubs names) {
        Map<Integer, String> players = new HashMap<>();
        for (LeaguePlayer player : career.market().players()) {
            players.put(player.id(), player.player().name());
        }
        List<String> bids = career.squads().desk().approaches().stream().map(b -> names.club(b.buyerClubId()).name()
                + " have bid " + CareerPages.pounds(b.fee()) + " for " + players.getOrDefault(b.playerId(), "a player"))
                .toList();
        model.put("bids", bids);
        int expiring = UserMarket.expiring(career);
        if (expiring > 0 && career.week() >= 1) {
            model.put("expiringContracts", expiring);
        }
        boolean window = UserMarket.window(career).isPresent();
        if (window) {
            model.put("windowText", MarketController.windowText(career));
        }
        model.put("anyBusiness", window || expiring > 0 && career.week() >= 1 || !bids.isEmpty());
    }
}
