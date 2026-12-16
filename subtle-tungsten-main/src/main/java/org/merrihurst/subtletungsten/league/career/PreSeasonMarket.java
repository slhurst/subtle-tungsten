package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.Bid;
import org.merrihurst.subtletungsten.league.market.ComputerMarket;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.MarketRound;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.league.market.Stopgaps;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * The pre-season transfer window.
 */
final class PreSeasonMarket implements PreSeasonStep {

    private final ClubRepository repository;
    private final YoungPlayers players;

    PreSeasonMarket(ClubRepository repository, YoungPlayers players) {
        this.repository = repository;
        this.players = players;
    }

    /**
     * The pre-season transfer window: a few rounds of the computer clubs' business, then signing for any club short of a
     * side.
     */
    @Override
    public Career apply(Career career, List<NewsItem> news) {
        Career current = career;
        List<Bid> approaches = new ArrayList<>();
        for (int round = 0; round < Rollover.PRE_SEASON_ROUNDS; round++) {
            MarketState state = Treasury.sync(current);
            Newcomers newcomers = new Newcomers(current, repository, players);
            MarketRound traded = ComputerMarket.trade(state, 0, current.userClubs(),
                    Streams.of(current.seed(), Purpose.MARKET, current.season(), 0, round),
                    newcomers.stopgaps(0, round), current.difficulty());
            Career moved = current.withMarket(traded.state())
                    .withSquads(current.squads().withAcademy(newcomers.academy()));
            news.addAll(Transfers.news(moved, traded.deals(), 0));
            approaches.addAll(traded.approaches());
            current = moved.withMoney(Treasury.postDeals(current.money(), traded.deals(), current.season(), 0));
        }
        MarketBook book = MarketBook.open(Treasury.sync(current), 0);
        Newcomers newcomers = new Newcomers(current, repository, players);
        Stopgaps stopgaps = newcomers.stopgaps(0, Rollover.PRE_SEASON_ROUNDS);
        for (var club : book.clubs()) {
            ComputerMarket.fillRoster(book, club.clubId(), stopgaps);
        }
        Career filled = current.withMarket(book.state())
                .withSquads(current.squads().withAcademy(newcomers.academy()));
        // Those signed to keep the user's squad able to play would otherwise appear unannounced
        news.addAll(Transfers.news(filled, book.deals(), 0));
        news.addAll(Transfers.approachNews(filled, Desk.best(approaches), 0));
        return filled.withMoney(Treasury.postDeals(current.money(), book.deals(),
                current.season(), 0)).withSquads(filled.squads().withDesk(
                        filled.squads().desk().withApproaches(Desk.best(approaches))));
    }
}
