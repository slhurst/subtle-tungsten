package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.sport.StatBook;

import java.util.Objects;

/**
 * A heading of a wide table of players (the squad, the market), drawn by {@code partials/tableHead} and explained in
 * the key under the table by {@code partials/tableKey}. Both read the same words, so what a pointer shows over a
 * heading is there for a keyboard and a touch screen too.
 *
 * @param heading what the column is called, which may be short
 * @param means   what it stands for, or {@code null} if it needs no explaining
 * @param order   which way it puts the players, such as "best first", or {@code null} if it orders nothing
 * @param href    the link that puts the table in its order, or {@code null} if it orders nothing by a link. The
 *                template puts it in unescaped, so whatever is in it must already be URL-encoded
 * @param sorted  the direction the table is sorted in by this column, as {@code aria-sort} has it, or {@code null} if
 *                the table is in another order
 * @param numeric whether it's over figures, set to the right, rather than words
 */
record TableHeading(String heading, String means, String order, String href, String sorted, boolean numeric) {

    /** Best first and most first are both down the page from the highest figure. */
    static final String DESCENDING = "descending";

    static final String ASCENDING = "ascending";

    TableHeading {
        Objects.requireNonNull(heading, "heading");
    }

    /**
     * @return a heading over words that orders nothing
     */
    static TableHeading words(String heading, String means) {
        return new TableHeading(heading, means, null, null, null, false);
    }

    /**
     * @return a heading over figures that orders nothing
     */
    static TableHeading figures(String heading, String means) {
        return new TableHeading(heading, means, null, null, null, true);
    }

    /**
     * @return a heading over one of the sport's columns, which orders nothing here
     */
    static TableHeading of(StatBook.Column column) {
        return new TableHeading(column.heading(), column.title(), null, null, null, column.numeric());
    }

    /**
     * @return what pointing at the heading says, or {@code null} if there's nothing to say
     */
    public String title() {
        if (order == null) {
            return means;
        }
        return means == null ? Character.toUpperCase(order.charAt(0)) + order.substring(1) : means + ", " + order;
    }

    /**
     * @return what the key says of the heading, or {@code null} if it leaves it out
     */
    public String explained() {
        if (order == null) {
            return means;
        }
        return means == null ? "Sorts " + order : means + ". Sorts " + order;
    }
}
