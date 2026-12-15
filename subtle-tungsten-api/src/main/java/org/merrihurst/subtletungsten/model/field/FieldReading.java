package org.merrihurst.subtletungsten.model.field;

/**
 * What a batter makes of the field they face, on top of how they've been told to play. A field only means something
 * compared with the standard one for the phase and bowler, so a batter facing the standard field reads nothing into
 * it.
 */
public enum FieldReading {
    /** Nothing in the field to play differently for. */
    NONE("playing the field as it comes"),
    /**
     * The field is spread to save boundaries, so the batter knocks the ball into the gaps in the ring for singles, and
     * takes fewer risks hitting into the deep where the fielders wait.
     */
    WORK_SINGLES("working the singles against the spread field"),
    /**
     * The field is up, saving singles or crowding the bat, so the batter hits over the ring into the empty outfield:
     * more boundaries, and more catches.
     */
    TAKE_ON("looking to hit over the top of the field"),
    /**
     * Catchers crowd the bat, so the batter plays late and with soft hands, letting edges drop short: fewer wickets,
     * fewer runs.
     */
    SOFT_HANDS("playing late with soft hands against the catchers"),
    /**
     * The field is set for the short ball, and the batter means to take it on: hooking and pulling for more boundaries,
     * and more often caught on the leg side by the men put there for it.
     */
    HOOK("taking on the short ball"),
    /**
     * The field is set for the short ball, and the batter means to sway and duck out of its way: fewer runs, and fewer
     * catches to the leg-side trap.
     */
    DUCK("ducking under the short ball"),
    /**
     * The leg side is packed, so the batter makes room to hit through the off side, where there's nobody: more runs,
     * and more risk playing against the line.
     */
    INTO_THE_OFF_SIDE("making room to hit into the open off side"),
    /**
     * The off side is packed, so the batter walks across to hit through the leg side, where there's nobody: more runs,
     * and more risk playing against the line.
     */
    INTO_THE_LEG_SIDE("walking across to hit into the open leg side");

    private final String description;

    FieldReading(String description) {
        this.description = description;
    }

    /**
     * @return what the batter is doing, to follow their name, e.g. "working the singles against the spread field"
     */
    public String description() {
        return description;
    }
}
