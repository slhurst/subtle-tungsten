package org.merrihurst.subtletungsten.league.market;

import java.util.List;

/**
 * What came of a round of the computer clubs' business.
 *
 * @param state     the market afterwards
 * @param deals     what was done
 * @param approaches bids for the user's players, for the user to answer
 */
public record MarketRound(MarketState state, List<Deal> deals, List<Bid> approaches) {
    public MarketRound {
        deals = List.copyOf(deals);
        approaches = List.copyOf(approaches);
    }
}
