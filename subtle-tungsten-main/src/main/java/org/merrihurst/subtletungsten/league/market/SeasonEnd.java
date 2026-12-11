package org.merrihurst.subtletungsten.league.market;

import java.util.List;

/**
 * The market after the season's contracts have run out.
 *
 * @param state       the market, in the new season
 * @param deals       the renewals, expiries and emergency signings
 * @param shortClubs  clubs left with too few players because there was nobody to sign, for the youth intake to make up
 */
public record SeasonEnd(MarketState state, List<Deal> deals, List<Integer> shortClubs) {
    public SeasonEnd {
        deals = List.copyOf(deals);
        shortClubs = List.copyOf(shortClubs);
    }
}
