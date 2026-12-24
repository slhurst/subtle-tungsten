package org.merrihurst.career.model;

import java.time.DayOfWeek;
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
 * @param traits     what the career's rules for money and the calendar ask of the format, which the sport gives it so
 *                   that those rules name none of its formats; not part of what makes two formats equal
 */
public record CompetitionFormat(String name, int rank, boolean canBeDrawn, Traits traits)
        implements Comparable<CompetitionFormat> {

    public CompetitionFormat {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(traits, "traits");
        if (rank < 0) {
            throw new IllegalArgumentException(name + "'s rank must not be negative");
        }
    }

    /**
     * A format with {@link Traits#plain}'s traits: a one-day event on a Sunday that draws, sells and costs as the
     * sport's yardstick does. It's for a sport whose formats need nothing more, such as a race; since equality ignores
     * the traits, one made with a sport's own name equals that sport's format but carries none of its numbers, so the
     * money's rules are only ever handed formats read from the sport's list.
     */
    public CompetitionFormat(String name, int rank, boolean canBeDrawn) {
        this(name, rank, canBeDrawn, Traits.plain(name));
    }

    /**
     * What a format means to the people who pay to watch it and the calendar that holds it. Each number is against the
     * sport's yardstick format, whose numbers are all 1: in cricket that's the T20, which draws the biggest crowd and
     * sells the most; a race would be motorsport's.
     *
     * @param label        the format's name as it starts a sentence, e.g. {@code Four-day}
     * @param days         how many days an event in it lasts, at most
     * @param usualDay     the day of the week an ordinary event in it starts on, which a forecast assumes
     * @param pricedOn     the day of the week its tickets are judged by
     * @param crowdDraw    how many an ordinary day of it draws
     * @param priceShare   what a day's ticket usually costs
     * @param foodAndDrink what a spectator spends on food and drink
     * @param merchandise  what a spectator spends on programmes and in the shop
     */
    public record Traits(String label, int days, DayOfWeek usualDay, DayOfWeek pricedOn, double crowdDraw,
                         double priceShare, double foodAndDrink, double merchandise) {

        public Traits {
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(usualDay, "usualDay");
            Objects.requireNonNull(pricedOn, "pricedOn");
            if (days < 1) {
                throw new IllegalArgumentException(label + " must last at least a day");
            }
            for (double share : new double[] {crowdDraw, priceShare, foodAndDrink, merchandise}) {
                if (!Double.isFinite(share) || share < 0) {
                    throw new IllegalArgumentException(label + "'s shares must be finite and not negative");
                }
            }
        }

        /**
         * @return the yardstick's traits: one day, a Sunday, and every number 1
         */
        public static Traits plain(String label) {
            return new Traits(label, 1, DayOfWeek.SUNDAY, DayOfWeek.SUNDAY, 1, 1, 1, 1);
        }

        /**
         * @return whether an event in the format lasts more than a day, which gives its crowd a shape over the days
         * and is played under floodlights only as an exception
         */
        public boolean multiDay() {
            return days > 1;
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
