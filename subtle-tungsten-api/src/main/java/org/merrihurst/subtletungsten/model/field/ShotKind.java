package org.merrihurst.subtletungsten.model.field;

/**
 * Whether a batter played one of the shots that aren't in the coaching book, and which. They send the ball behind the
 * wicket or to the side of the ground the bowler wasn't bowling to, so they're worth playing when those are left open.
 * Which of the ordinary shots a batter played isn't modelled: the ball's line and length say where it went. Matches are
 * saved with these names.
 */
public enum ShotKind {
    /** Any shot from the coaching book, or none. */
    ORTHODOX("orthodox shot"),
    /** The ramp, helped over the slips with an open face, or over the shoulder to fine leg, when it's called a scoop. */
    RAMP("ramp"),
    /** Swept with the bat turned over, from outside leg stump round to the off side behind square. */
    REVERSE_SWEEP("reverse sweep"),
    /** Hit as a batter of the other hand would, having changed hands and feet as the bowler came in. */
    SWITCH_HIT("switch hit");

    private final String label;

    ShotKind(String label) {
        this.label = label;
    }

    /**
     * @return what it's called, in lower case for use mid-sentence
     */
    public String label() {
        return label;
    }

    /**
     * @param legSide whether it went, or was meant to go, to the leg side
     * @return what it's called there, as a ramp over the leg side is a scoop
     */
    public String label(boolean legSide) {
        return this == RAMP && legSide ? "scoop" : label;
    }
}
