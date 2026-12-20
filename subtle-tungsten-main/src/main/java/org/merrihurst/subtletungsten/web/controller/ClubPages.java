package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.UserMarket;
import org.merrihurst.career.competition.SeasonCalendar;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What the hub says about the user's squad and market business, which the squad and market pages deal with.
 */
final class ClubPages {

    private ClubPages() {
    }

    /**
     * @return the club's page, where its name is shown elsewhere, or {@code null} for an amateur club, which has none
     */
    static String href(Clubs names, int clubId) {
        return names.amateur(clubId) ? null : "/career/clubs/" + clubId;
    }

    /**
     * @return {@link #href(Clubs, int)}, saying which page the link is on so that the club's leads back to it
     * @param from one of the names {@link BackLink} knows, which need no encoding, as it's added as it is
     */
    static String href(Clubs names, int clubId, String from) {
        String href = href(names, clubId);
        return href == null ? null : href + "?from=" + from;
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
     * @param expiringContracts what's said of the contracts that run out at the end of the season, if any do and the
     *                          season has begun
     * @param expiringPlayers   whose they are, by name
     * @param windowText        what the transfer window allows, if it's open
     */
    record Business(List<String> bids, String expiringContracts, List<Expiring> expiringPlayers, String windowText,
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
        String said = expiring.size() == 1 ? "One of your players' contracts runs"
                : expiring.size() + " of your players' contracts run";
        return new Business(bids, expiringShown ? said : null, expiring,
                window ? MarketController.windowText(career) : null, window || expiringShown || !bids.isEmpty());
    }

    /**
     * The user's players whose contracts end with this season, by name, the same ones {@link UserMarket#expiring}
     * counts.
     */
    static List<Expiring> expiring(Career career) {
        Map<Integer, String> players = career.market().names();
        return UserMarket.expiringPlayers(career).stream()
                .map(id -> new Expiring(players.getOrDefault(id, "A player"), "/career/squad/player?id=" + id))
                .sorted(Comparator.comparing(Expiring::name))
                .toList();
    }

    /**
     * While the transfer window is open, a reminder at the top of the hub, as the business card that also says so is
     * well down the page. Dismissed, it stays away until the next window opens.
     */
    static Optional<MoneyAlerts.Alert> windowAlert(Career career) {
        return UserMarket.window(career).map(window -> new MoneyAlerts.Alert(
                MarketController.windowText(career) + ". Buy and sell players on the transfer market.",
                "/career/market", false, "dismissed:window:" + career.id() + ":" + career.season(), window.name()));
    }

    /**
     * In the season's last weeks, a reminder at the top of the hub that players will leave unless they're renewed.
     */
    static Optional<MoneyAlerts.Alert> contractAlert(Career career) {
        if (career.week() <= SeasonCalendar.WEEKS - CONTRACT_ALERT_WEEKS) {
            return Optional.empty();
        }
        List<Integer> players = UserMarket.expiringPlayers(career);
        int count = players.size();
        if (count == 0) {
            return Optional.empty();
        }
        // Dismissed, it stays away for the rest of the season unless another player's contract joins the list: renewing
        // one of them doesn't bring it back, and next season's contracts are new news
        return Optional.of(new MoneyAlerts.Alert(count + (count == 1 ? " player's contract runs" : " players' contracts run")
                + " out at the end of the season, and they leave"
                + " unless you renew " + (count == 1 ? "it" : "them") + ".", "/career/squad", true,
                "dismissed:contracts:" + career.id() + ":" + career.season(),
                players.stream().sorted().map(String::valueOf).collect(Collectors.joining(" "))));
    }
}
