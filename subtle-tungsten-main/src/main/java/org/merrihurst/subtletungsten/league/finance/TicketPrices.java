package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Collection;
import java.util.Collections;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.ToLongBiFunction;

/**
 * What a club charges for a day's ticket in each of its sport's formats, in pounds. A format's day may be worth less to
 * the public than another's, so it usually costs less ({@link CompetitionFormat.Traits#priceShare}): in cricket a day
 * of a four-day match costs less than a one-day match or a T20.
 * <p>
 * The prices are kept by format, not in a field for each, so that a sport's own formats are priced without the
 * career naming them; a save keeps them by the formats' names.
 *
 * @param byFormat a price for each of the sport's formats
 */
public record TicketPrices(SortedMap<CompetitionFormat, Long> byFormat) {

    /**
     * What an amateur club's ticket costs, with no division to price it.
     */
    static final long AMATEUR = 6;

    public TicketPrices {
        Objects.requireNonNull(byFormat, "byFormat");
        byFormat = Collections.unmodifiableSortedMap(new TreeMap<>(byFormat));
    }

    /**
     * @param division the club's, or {@code null} for an amateur club
     * @return what a ticket for the sport's yardstick format ordinarily costs at this level, the price every other
     * format's is a share of
     */
    public static long basePrice(Division division) {
        return division == null ? AMATEUR : TierEconomics.of(division).ticketPrice();
    }

    /**
     * @param division the club's, or {@code null} for an amateur club
     * @return what a day of the format ordinarily costs at this level
     */
    public static long usualPrice(Division division, CompetitionFormat format) {
        return Math.round(basePrice(division) * format.traits().priceShare());
    }

    /**
     * @param division the club's, or {@code null} for an amateur club
     * @return what a club at this level ordinarily charges for each of the formats
     */
    public static TicketPrices usual(Division division, Collection<CompetitionFormat> formats) {
        SortedMap<CompetitionFormat, Long> prices = new TreeMap<>();
        formats.forEach(format -> prices.put(format, usualPrice(division, format)));
        return new TicketPrices(prices);
    }

    /**
     * @throws IllegalArgumentException for a format the prices have no price for
     */
    public long price(CompetitionFormat format) {
        Long price = byFormat.get(format);
        if (price == null) {
            throw new IllegalArgumentException("There's no price for " + format);
        }
        return price;
    }

    /**
     * @return the prices with the format's changed, or added if the prices had none for it
     */
    public TicketPrices with(CompetitionFormat format, long price) {
        SortedMap<CompetitionFormat, Long> prices = new TreeMap<>(byFormat);
        prices.put(format, price);
        return new TicketPrices(prices);
    }

    /**
     * @return each format's price changed by {@code change}, which is given the format and its price
     */
    public TicketPrices map(ToLongBiFunction<CompetitionFormat, Long> change) {
        SortedMap<CompetitionFormat, Long> prices = new TreeMap<>();
        byFormat.forEach((format, price) -> prices.put(format, change.applyAsLong(format, price)));
        return new TicketPrices(prices);
    }
}
