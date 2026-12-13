package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.model.league.Contract;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What the hub says about the user's squad and market business, which the squad and market pages deal with.
 */
final class ClubPages {

    private ClubPages() {
    }

    /**
     * The weeks at the end of the season in which contracts that run out are an alert at the top of the hub, as well as
     * business further down it: the last month, which takes in the week Continue stops to say so.
     */
    static final int CONTRACT_ALERT_WEEKS = 4;

    /**
     * A player whose contract runs out at the end of the season, linked to his page, where it can be renewed.
     */
    record Expiring(String name, String href) {
    }

    /**
     * What the user's club has waiting on it: bids to answer, contracts running out and the transfer window.
     *
     * @param expiringContracts how many contracts run out at the end of the season, if any do and the season has
     *                          begun
     * @param expiringPlayers   whose they are, by name
     * @param windowText        what the transfer window allows, if it's open
     */
    record Business(List<String> bids, Integer expiringContracts, List<Expiring> expiringPlayers, String windowText,
                    boolean anyBusiness) implements PageModel.Part {
    }

    static Business business(Career career, Clubs names) {
        Map<Integer, String> players = career.market().names();
        List<String> bids = career.squads().desk().approaches().stream().map(b -> names.club(b.buyerClubId()).name()
                + " have bid " + CareerPages.pounds(b.fee()) + " for " + players.getOrDefault(b.playerId(), "a player"))
                .toList();
        List<Expiring> expiring = career.week() >= 1 ? expiring(career) : List.of();
        boolean expiringShown = !expiring.isEmpty();
        boolean window = UserMarket.window(career).isPresent();
        return new Business(bids, expiringShown ? expiring.size() : null, expiring,
                window ? MarketController.windowText(career) : null, window || expiringShown || !bids.isEmpty());
    }

    /**
     * The user's players whose contracts end with this season, by name, the same ones {@link UserMarket#expiring}
     * counts.
     */
    static List<Expiring> expiring(Career career) {
        if (career.userClub().isEmpty()) {
            return List.of();
        }
        int club = career.userClub().getAsInt();
        Map<Integer, String> players = career.market().names();
        return career.market().contracts().stream()
                .filter(c -> c.clubId() == club && c.expirySeason() <= career.season())
                .map(Contract::playerId)
                .filter(players::containsKey)
                .map(id -> new Expiring(players.get(id), "/career/squad/player?id=" + id))
                .sorted(Comparator.comparing(Expiring::name))
                .toList();
    }

    /**
     * In the season's last weeks, a reminder at the top of the hub that players will leave unless they're renewed.
     */
    static Optional<MoneyAlerts.Alert> contractAlert(Career career) {
        if (career.week() <= SeasonCalendar.WEEKS - CONTRACT_ALERT_WEEKS) {
            return Optional.empty();
        }
        int count = expiring(career).size();
        if (count == 0) {
            return Optional.empty();
        }
        return Optional.of(new MoneyAlerts.Alert(count + (count == 1 ? " player's contract runs" : " players' contracts run")
                + " out at the end of the season, and " + (count == 1 ? "he leaves" : "they leave")
                + " unless you renew " + (count == 1 ? "it" : "them") + ".", "/career/squad", true));
    }
}
