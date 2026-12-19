package org.merrihurst.subtletungsten.model.league;

import java.util.Objects;

/**
 * A format a sport's competitions are played in: data, as a division is ({@link Division}), so that a sport lists its
 * own and the career names none. Cricket's three, the four-day, one-day and T20 matches every pair of clubs in a
 * division meets in, are {@code league.cricket.CricketFormats}'s. A motorsport would have one, the race, or two with a
 * sprint beside it, and a race could never be drawn.
 * <p>
 * A format is known by its {@link #name()}, which is saved in careers, so a format is never renamed. Two formats are
 * equal when their names are, and they sort by {@link #rank()}, their place in the sport's listing, which is the order
 * every list of formats is shown and played in, as the enum's was. A sport gives each of its formats a rank of its
 * own; two of one rank sort by name, so that a sorted map never takes one for the other.
 *
 * @param name       what it's saved as, e.g. {@code FOUR_DAY}
 * @param rank       its place in its sport's listing, from 0
 * @param canBeDrawn whether an event in the format that isn't finished is a draw: in cricket a multi-day match is, and
 *                   a limited-overs one is a no result instead
 */
public record CompetitionFormat(String name, int rank, boolean canBeDrawn) implements Comparable<CompetitionFormat> {

    public CompetitionFormat {
        Objects.requireNonNull(name, "name");
        if (rank < 0) {
            throw new IllegalArgumentException(name + "'s rank must not be negative");
        }
    }

    @Override
    public int compareTo(CompetitionFormat other) {
        int byRank = Integer.compare(rank, other.rank);
        return byRank != 0 ? byRank : name.compareTo(other.name);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CompetitionFormat format && name.equals(format.name);
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    /**
     * @return its name, as an enum's was, which pages, links and saved keys go by
     */
    @Override
    public String toString() {
        return name;
    }
}
