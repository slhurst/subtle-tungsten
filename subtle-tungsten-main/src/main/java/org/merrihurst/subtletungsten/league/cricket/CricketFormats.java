package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.List;

/**
 * Cricket's three formats, in the order they're listed and played: the one place a format is named. The names are
 * saved in careers, so they never change.
 */
public final class CricketFormats {

    public static final CompetitionFormat FOUR_DAY = new CompetitionFormat("FOUR_DAY", 0, true);
    public static final CompetitionFormat ONE_DAY = new CompetitionFormat("ONE_DAY", 1, false);
    public static final CompetitionFormat T20 = new CompetitionFormat("T20", 2, false);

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
}
