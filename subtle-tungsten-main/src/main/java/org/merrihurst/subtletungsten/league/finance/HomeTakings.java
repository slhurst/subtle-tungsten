package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.Map;

/**
 * What a club's home days should take in a season, which its board budgets the wages on. It follows the crowds the
 * club should draw, so a popular club whose following fills its ground is trusted with more than one whose ground is
 * half empty, however big the ground.
 */
public final class HomeTakings {

    /**
     * A board budgets on this share of what its crowds should bring, so that a wet summer or a poor run doesn't leave the
     * wages unpaid. At this share an ordinary club's budget came out about where it was when boards reckoned on a fixed
     * share of their seats.
     */
    static final double PRUDENCE = 0.6;

    private HomeTakings() {
    }

    /**
     * @param prices   the club's ticket prices
     * @param capacity the ground's open seats
     * @param spend    what its spectators spend beyond their tickets
     * @param days     the days of league cricket it has at home, by format, leaving out cup ties, whose gates are shared
 *                 and can't be counted on
     * @return the gates and concessions a board expects of the season
     */
    public static long expected(Support support, TicketPrices prices, int capacity, Concessions spend,
                                Map<CompetitionFormat, Integer> days) {
        double takings = 0;
        for (var entry : days.entrySet()) {
            CompetitionFormat format = entry.getKey();
            long price = prices.price(format);
            MatchDay day = AttendanceModel.typicalDay(format, support, price, capacity);
            double crowd = Math.min(capacity, AttendanceModel.expectedDemand(day));
            takings += entry.getValue() * crowd * (price + spend.perHead(format));
        }
        return Math.round(takings * PRUDENCE);
    }
}
