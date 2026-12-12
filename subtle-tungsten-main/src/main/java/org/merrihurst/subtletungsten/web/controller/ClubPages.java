package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.UserMarket;

import java.util.List;
import java.util.Map;

/**
 * What the hub says about the user's squad and market business, which the squad and market pages deal with.
 */
final class ClubPages {

    private ClubPages() {
    }

    /**
     * What the user's club has waiting on it: bids to answer, contracts running out and the transfer window.
     *
     * @param expiringContracts how many contracts run out at the end of the season, if any do and the season has
     *                          begun
     * @param windowText        what the transfer window allows, if it's open
     */
    record Business(List<String> bids, Integer expiringContracts, String windowText, boolean anyBusiness)
            implements PageModel.Part {
    }

    static Business business(Career career, Clubs names) {
        Map<Integer, String> players = career.market().names();
        List<String> bids = career.squads().desk().approaches().stream().map(b -> names.club(b.buyerClubId()).name()
                + " have bid " + CareerPages.pounds(b.fee()) + " for " + players.getOrDefault(b.playerId(), "a player"))
                .toList();
        int expiring = UserMarket.expiring(career);
        boolean expiringShown = expiring > 0 && career.week() >= 1;
        boolean window = UserMarket.window(career).isPresent();
        return new Business(bids, expiringShown ? expiring : null, window ? MarketController.windowText(career) : null,
                window || expiringShown || !bids.isEmpty());
    }
}
