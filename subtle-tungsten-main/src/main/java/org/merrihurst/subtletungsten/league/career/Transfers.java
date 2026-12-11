package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.Deal;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import org.merrihurst.subtletungsten.league.market.Bid;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.OptionalInt;

/**
 * The news of a market round's deals that concern the user's club.
 */
final class Transfers {

    private Transfers() {
    }

    static List<NewsItem> news(Career career, List<Deal> deals, int week) {
        OptionalInt user = career.userClub();
        List<NewsItem> news = new ArrayList<>();
        if (user.isEmpty()) {
            return news;
        }
        int club = user.getAsInt();
        for (Deal deal : deals) {
            String player = career.market().players().stream().filter(p -> p.id() == deal.playerId())
                    .map(LeaguePlayer::player).map(p -> p.name()).findFirst().orElse("A player");
            String text = switch (deal.type()) {
                case TRANSFER -> deal.toClubId() == club ? player + " has joined you for " + pounds(deal.fee())
                        : deal.fromClubId() == club ? player + " has left you for " + pounds(deal.fee()) : null;
                case FREE_SIGNING -> deal.toClubId() == club ? player + " has signed as a free agent" : null;
                case LOAN -> deal.toClubId() == club ? player + " has joined you on loan"
                        : deal.fromClubId() == club ? player + " has gone out on loan" : null;
                case EXPIRY -> deal.fromClubId() == club ? player + "'s contract has run out" : null;
                case RELEASE -> deal.fromClubId() == club ? player + " has been released" : null;
                case RENEWAL -> deal.fromClubId() == club ? player + " has signed a new contract" : null;
                case RECALL -> deal.toClubId() == club ? player + " has been recalled from his loan"
                        : deal.fromClubId() == club ? player + " has been recalled by his club" : null;
            };
            if (text != null) {
                news.add(new NewsItem(career.season(), week, text));
            }
        }
        return news;
    }

    /**
     * News of the bids other clubs have made for the user's players.
     */
    static List<NewsItem> approachNews(Career career, List<Bid> approaches, int week) {
        Map<Integer, String> names = new HashMap<>();
        career.market().players().forEach(p -> names.put(p.id(), p.player().name()));
        return approaches.stream().map(bid -> new NewsItem(career.season(), week, "A club has bid "
                + pounds(bid.fee()) + " for " + names.getOrDefault(bid.playerId(), "one of your players"))).toList();
    }

    static String pounds(long amount) {
        return amount == 0 ? "nothing" : "£" + String.format("%,d", amount);
    }
}
