package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.Objects;

/**
 * A day of cricket at a club's ground.
 *
 * @param crowd       how many came
 * @param ticketPrice in pounds
 * @param cup         whether it was a cup tie, whose gate is split and so is posted as {@link LedgerCategory#CUP_GATE}
 * @param format      what was played, which decides what the crowd spends (see {@link Concessions})
 * @param sky         the day's forecast, or {@code null} if it's not known
 * @param side        whose match it was, which its takings are posted as
 */
public record HomeDay(int crowd, long ticketPrice, boolean cup, CompetitionFormat format, Weather.Sky sky,
                      Category side) {
    public HomeDay {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(side, "side");
    }

    /**
     * A day of the men's cricket.
     */
    public HomeDay(int crowd, long ticketPrice, boolean cup, CompetitionFormat format, Weather.Sky sky) {
        this(crowd, ticketPrice, cup, format, sky, Category.MEN);
    }

    /**
     * @return the same day with another crowd, as when a double-header's is shared
     */
    public HomeDay withCrowd(int newCrowd) {
        return new HomeDay(newCrowd, ticketPrice, cup, format, sky, side);
    }

    /**
     * @return the same day, for another side's match
     */
    public HomeDay forSide(Category newSide) {
        return new HomeDay(crowd, ticketPrice, cup, format, sky, newSide);
    }
}
