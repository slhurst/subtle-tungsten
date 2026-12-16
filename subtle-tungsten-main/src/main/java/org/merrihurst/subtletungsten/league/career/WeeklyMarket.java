package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.Bid;
import org.merrihurst.subtletungsten.league.market.ComputerMarket;
import org.merrihurst.subtletungsten.league.market.Deal;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.MarketRound;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.Stopgaps;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The market's part of a week, which comes before the cricket so that clubs play with the players they have signed.
 */
final class WeeklyMarket {

    private WeeklyMarket() {
    }

    /**
     * The week's business before play: the mid-season window's rounds, and signing for any club that can't field a side.
     * The best bid for one of the user's players is something they come to.
     */
    static Career business(Career career, int week, Newcomers newcomers, List<NewsItem> news,
                           List<Decision> arrivals) {
        MarketState state = Treasury.sync(career);
        List<Deal> deals = new ArrayList<>();
        // The user does their own club's business; the computer only bids for their players
        Set<Integer> userClubs = career.userClubs();
        List<Bid> approaches = List.of();
        if (week == 12 || week == 13) {
            MarketRound round = ComputerMarket.trade(state, week, userClubs,
                    Streams.of(career.seed(), Purpose.MARKET, career.season(), week), newcomers.stopgaps(week, 0),
                    career.difficulty());
            state = round.state();
            deals.addAll(round.deals());
            approaches = new ArrayList<>(round.approaches());
            // Those who want to leave are bid for too, from a generator of their own, so the market's round is the same
            approaches.addAll(ComputerMarket.suitors(state, week, userClubs,
                    career.squads().dressingRoom().wantingAway(),
                    Streams.of(career.seed(), Purpose.DRESSING_ROOM, career.season(), week)));
        }
        MarketBook book = MarketBook.open(state, week);
        Stopgaps stopgaps = newcomers.stopgaps(week, 1);
        for (var club : state.clubs()) {
            ComputerMarket.fillRoster(book, club.clubId(), stopgaps);
        }
        deals.addAll(book.deals());
        Career moved = career.withMarket(book.state())
                .withSquads(career.squads().withAcademy(newcomers.academy()))
                .withMoney(Treasury.postDeals(career.money(), deals, career.season(), week));
        news.addAll(Transfers.news(moved, deals, week));
        news.addAll(Transfers.approachNews(moved, approaches, week));
        Career after = moved.withSquads(moved.squads().withDesk(moved.squads().desk()
                .withApproaches(Desk.best(approaches))));
        after.squads().desk().approaches().stream().findFirst().ifPresent(bid -> arrivals.add(
                new Decision.BidReceived(bid.playerId(), bid.buyerClubId(), bid.fee())));
        return after;
    }
}
