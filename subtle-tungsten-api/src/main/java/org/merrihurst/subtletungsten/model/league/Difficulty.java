package org.merrihurst.subtletungsten.model.league;

/**
 * How hard the computer is to beat (see {@code docs/difficulty.md}). It changes only how well the computer's captains
 * make their calls and how well computer clubs judge players, never the odds of any ball.
 */
public enum Difficulty {
    EASY("Easy"),
    /** The computer as it has always played. */
    NORMAL("Normal"),
    HARD("Hard");

    private final String label;

    Difficulty(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
