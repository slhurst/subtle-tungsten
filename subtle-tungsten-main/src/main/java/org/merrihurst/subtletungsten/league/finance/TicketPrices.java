package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.function.ToLongBiFunction;

/**
 * What a club charges for a day's ticket in each format, in pounds. A day of a four-day match is worth less to the
 * public than a one-day match or a T20, so it usually costs less.
 */
public record TicketPrices(long fourDay, long oneDay, long t20) {

    /**
     * What a four-day day usually costs, as a share of a limited-overs ticket.
     */
    public static final double FOUR_DAY_SHARE = 0.75;

    /**
     * What an amateur club's ticket costs, with no division to price it.
     */
    static final long AMATEUR = 6;

    /**
     * @return the same price for every format, which is what a career saved before prices were set by format had
     */
    public static TicketPrices uniform(long price) {
        return new TicketPrices(price, price, price);
    }

    /**
     * @param division the club's, or {@code null} for an amateur club
     * @return what a club at this level ordinarily charges
     */
    public static TicketPrices usual(Division division) {
        long limitedOvers = division == null ? AMATEUR : TierEconomics.of(division).ticketPrice();
        return new TicketPrices(Math.round(limitedOvers * FOUR_DAY_SHARE), limitedOvers, limitedOvers);
    }

    public long price(CompetitionFormat format) {
        return switch (format) {
            case FOUR_DAY -> fourDay;
            case ONE_DAY -> oneDay;
            case T20 -> t20;
        };
    }

    public TicketPrices with(CompetitionFormat format, long price) {
        return switch (format) {
            case FOUR_DAY -> new TicketPrices(price, oneDay, t20);
            case ONE_DAY -> new TicketPrices(fourDay, price, t20);
            case T20 -> new TicketPrices(fourDay, oneDay, price);
        };
    }

    /**
     * @return each format's price changed by {@code change}, which is given the format and its price
     */
    public TicketPrices map(ToLongBiFunction<CompetitionFormat, Long> change) {
        TicketPrices changed = this;
        for (CompetitionFormat format : CompetitionFormat.values()) {
            changed = changed.with(format, change.applyAsLong(format, price(format)));
        }
        return changed;
    }
}
