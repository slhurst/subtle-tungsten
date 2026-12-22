package org.merrihurst.subtletungsten.model.players;

/**
 * A part of the batting order, which a batter may prefer to bat in (see {@link BattingPreference}). The roles are in
 * order down the card, so how many lie between two of them says how far out of their place a batter is.
 */
public enum BattingRole {
    /** Positions 1 and 2, who face the new ball. */
    OPENER("Opener", "opening", 2),
    /** Positions 3 and 4, who come in early and build the innings. */
    TOP_ORDER("Top order", "batting in the top order", 4),
    /** Positions 5 to 7, who bat with the old ball and against spin. */
    MIDDLE_ORDER("Middle order", "batting in the middle order", 7),
    /** Positions 8 to 11, who come in late, to finish an innings or to hang on. */
    LOWER_ORDER("Lower order", "batting in the lower order", Integer.MAX_VALUE);

    private final String label;
    private final String batting;
    private final int last;

    BattingRole(String label, String batting, int last) {
        this.label = label;
        this.batting = batting;
        this.last = last;
    }

    /**
     * @param position the place in the order, from 1 for the first opener. Any place beyond the eleventh, which a
     *                 replacement for a concussed batter may take, is the lower order's
     * @return the role that bats there
     * @throws IllegalArgumentException if the position is below 1
     */
    public static BattingRole at(int position) {
        if (position < 1) {
            throw new IllegalArgumentException("Batting positions start at 1: " + position);
        }
        for (BattingRole role : values()) {
            if (position <= role.last) {
                return role;
            }
        }
        throw new IllegalStateException("The lower order takes every place beyond the middle order's");
    }

    /**
     * @return how many roles lie between this one and another, so 0 for the same role and 3 from opener to the lower
     * order
     */
    public int stepsFrom(BattingRole other) {
        return Math.abs(ordinal() - other.ordinal());
    }

    /**
     * @return the role's name, as a heading or a cell shows it
     */
    public String label() {
        return label;
    }

    /**
     * @return where the role bats, as it ends a sentence such as "a preference for opening"
     */
    public String batting() {
        return batting;
    }
}
