package org.merrihurst.career;

import org.merrihurst.career.choices.ClubChoicesFor;
import org.merrihurst.career.finance.FinanceEngine;
import org.merrihurst.career.finance.TicketPrices;
import org.merrihurst.career.world.ClubDirectory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the clubs sell before the season: tickets and memberships.
 */
final class PreSeasonTickets implements PreSeasonStep {

    private final ClubDirectory repository;
    private final ClubChoicesFor choices;

    PreSeasonTickets(ClubDirectory repository, ClubChoicesFor choices) {
        this.repository = repository;
        this.choices = choices;
    }

    /**
     * Ticket prices for the season, and members' money, which comes in before it starts.
     */
    @Override
    public Career apply(Career career, List<NewsItem> news) {
        Clubs clubs = new Clubs(repository, career);
        Map<Integer, TicketPrices> prices = new HashMap<>(career.money().ticketPrices());
        Money money = career.money();
        for (int clubId : career.competition().divisions().keySet().stream().sorted().toList()) {
            prices.put(clubId, choices.of(clubId).ticketPrices(career, clubId));
            money = Treasury.post(money, clubId, career.season(), 0,
                    List.of(FinanceEngine.memberships(clubs.support(clubId))));
        }
        return career.withMoney(money.withTicketPrices(prices));
    }
}
