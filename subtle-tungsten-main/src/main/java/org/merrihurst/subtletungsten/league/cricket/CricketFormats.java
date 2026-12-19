package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Cricket's three formats, in the order they're listed and played: the one place a format is named. The names are
 * saved in careers, so they never change.
 */
public final class CricketFormats {

    // A day of four-day cricket is a quiet crowd that brings its own sandwiches; a T20 an evening out with a bar and the
    // most children to sell a shirt to, so it's the yardstick the others are measured against
    public static final CompetitionFormat FOUR_DAY = new CompetitionFormat("FOUR_DAY", 0, true,
            new CompetitionFormat.Traits("Four-day", 4, DayOfWeek.TUESDAY, DayOfWeek.TUESDAY, 0.25, 0.75, 0.8, 0.6));
    public static final CompetitionFormat ONE_DAY = new CompetitionFormat("ONE_DAY", 1, false,
            new CompetitionFormat.Traits("One-day", 1, DayOfWeek.SUNDAY, DayOfWeek.SUNDAY, 0.7, 1, 1.0, 1.0));
    public static final CompetitionFormat T20 = new CompetitionFormat("T20", 2, false,
            new CompetitionFormat.Traits("T20", 1, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, 1.0, 1, 1.3, 1.2));

    /**
     * All three, in their order.
     */
    public static final List<CompetitionFormat> ALL = List.of(FOUR_DAY, ONE_DAY, T20);

    private CricketFormats() {
    }

    /**
     * @return the format of this name, as an enum's {@code valueOf} was
     * @throws IllegalArgumentException if cricket has no format of the name
     */
    public static CompetitionFormat named(String name) {
        for (CompetitionFormat format : ALL) {
            if (format.name().equals(name)) {
                return format;
            }
        }
        throw new IllegalArgumentException("No cricket format is named " + name);
    }

    /**
     * Chooses one of three values by the format, as a switch over the enum did, for the rules that hold a number or
     * word for each of cricket's formats.
     *
     * @throws IllegalArgumentException for a format that isn't cricket's
     */
    public static <T> T pick(CompetitionFormat format, T fourDay, T oneDay, T t20) {
        if (format.equals(FOUR_DAY)) {
            return fourDay;
        }
        if (format.equals(ONE_DAY)) {
            return oneDay;
        }
        if (format.equals(T20)) {
            return t20;
        }
        throw new IllegalArgumentException(format + " isn't a cricket format");
    }

    /**
     * @return a club's prices for a day of each of cricket's formats, as the tickets page sets them
     */
    public static TicketPrices prices(long fourDay, long oneDay, long t20) {
        return new TicketPrices(new TreeMap<>(Map.of(FOUR_DAY, fourDay, ONE_DAY, oneDay, T20, t20)));
    }
}
