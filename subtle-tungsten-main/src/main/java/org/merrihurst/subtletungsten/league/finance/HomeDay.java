package org.merrihurst.subtletungsten.league.finance;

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
 */
public record HomeDay(int crowd, long ticketPrice, boolean cup, CompetitionFormat format, Weather.Sky sky) {
    public HomeDay {
        Objects.requireNonNull(format, "format");
    }
}
