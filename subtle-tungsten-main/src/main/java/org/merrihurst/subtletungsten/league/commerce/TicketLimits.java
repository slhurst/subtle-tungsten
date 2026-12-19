package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.model.league.Division;

/**
 * How far a club may take its ticket prices from its division's usual ones, which the user's prices are held to
 * whether they're set on the tickets page or kept from an earlier season.
 */
public final class TicketLimits {

    /**
     * The cheapest a ticket may be, as a share of the usual price.
     */
    private static final double CHEAPEST = 0.5;

    /**
     * The dearest a ticket may be, as a multiple of the usual price.
     */
    private static final double DEAREST = 3;

    private TicketLimits() {
    }

    /**
     * @return the prices kept within what the club's division allows
     */
    public static TicketPrices clamped(Career career, int club, TicketPrices prices) {
        return clamped(career.competition().divisions().get(club), prices);
    }

    /**
     * @return the prices kept within what a club in the division may charge
     */
    public static TicketPrices clamped(Division division, TicketPrices prices) {
        TicketPrices usual = TicketPrices.usual(division);
        return prices.map((format, price) -> Math.clamp(price, cheapest(usual.price(format)),
                dearest(usual.price(format))));
    }

    /**
     * @return the cheapest a ticket may be where it's usually this much
     */
    public static long cheapest(long usual) {
        return Math.max(1, Math.round(usual * CHEAPEST));
    }

    /**
     * @return the dearest a ticket may be where it's usually this much
     */
    public static long dearest(long usual) {
        return Math.round(usual * DEAREST);
    }
}
