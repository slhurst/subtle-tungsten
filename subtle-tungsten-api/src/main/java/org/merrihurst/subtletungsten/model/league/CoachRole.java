package org.merrihurst.subtletungsten.model.league;

/**
 * What a coach is employed to do. A club has one coach in each role.
 */
public enum CoachRole {
    /** Runs the coaching as a whole: the fielding and keeping, and the side's form. */
    HEAD("Head coach"),
    BATTING("Batting coach"),
    BOWLING("Bowling coach");

    private final String label;

    CoachRole(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
