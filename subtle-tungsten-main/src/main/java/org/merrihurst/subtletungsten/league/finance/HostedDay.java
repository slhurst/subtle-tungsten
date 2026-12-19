package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.Objects;

/**
 * A day of a club's events at its own ground: the days it hosts, whose gate and takings are its own.
 *
 * @param crowd       how many came
 * @param ticketPrice in pounds
 * @param cup         whether it was a cup tie, whose gate is split and so is posted as {@link LedgerCategory#CUP_GATE}
 * @param format      what was played, which decides what the crowd spends (see {@link Concessions})
 * @param sky         the day's forecast, or {@code null} if it's not known
 * @param side        whose match it was, which its takings are posted as
 */
public record HostedDay(int crowd, long ticketPrice, boolean cup, CompetitionFormat format, Weather.Sky sky,
                        Category side) {
    public HostedDay {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(side, "side");
    }

    /**
     * A day of the men's cricket.
     */
    public HostedDay(int crowd, long ticketPrice, boolean cup, CompetitionFormat format, Weather.Sky sky) {
        this(crowd, ticketPrice, cup, format, sky, Category.MEN);
    }

    /**
     * @return the same day with another crowd, as when a double-header's is shared
     */
    public HostedDay withCrowd(int newCrowd) {
        return new HostedDay(newCrowd, ticketPrice, cup, format, sky, side);
    }

    /**
     * @return the same day, for another side's match
     */
    public HostedDay forSide(Category newSide) {
        return new HostedDay(crowd, ticketPrice, cup, format, sky, newSide);
    }
}
