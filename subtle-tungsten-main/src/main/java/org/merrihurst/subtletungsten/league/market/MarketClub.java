package org.merrihurst.subtletungsten.league.market;

import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Objects;

/**
 * What the market needs to know about a club. The caller builds it from the board's budget and the ledger.
 *
 * @param wageBudget the most it may pay in wages a year, in pounds
 * @param cash       what it can spend on fees
 * @param embargoed  whether it's barred from bringing players in, as in administration
 */
public record MarketClub(int clubId, Division division, long wageBudget, long cash, boolean embargoed) {
    public MarketClub {
        Objects.requireNonNull(division, "division");
    }

    MarketClub spend(long amount) {
        return new MarketClub(clubId, division, wageBudget, cash - amount, embargoed);
    }
}
