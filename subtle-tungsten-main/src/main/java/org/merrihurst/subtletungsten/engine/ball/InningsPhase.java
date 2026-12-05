package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.MatchType;

/**
 * The phases of a limited-overs innings. The fielding restrictions differ between them, so the odds of each ball do
 * too (see {@link BallOdds#inPhase}), and so does how a captain tells the batters to play. Like {@link BallCondition},
 * it lives beside the calculator, so what the user is told can't drift from what the field does.
 */
public enum InningsPhase {
    /**
     * The opening overs, with only two fielders allowed outside the circle: gaps open up for boundaries, and the
     * fielders crowding the bat catch more of the shots in the air.
     */
    POWERPLAY("Powerplay", "Only two fielders outside the circle: more boundaries, and more catches in the ring."),
    /**
     * The overs between the powerplay and the death. The field spreads out, so batters work the ball into gaps for
     * singles and scoring slows.
     */
    MIDDLE_OVERS("Middle overs", "The field is spread: singles are easy, boundaries harder to find."),
    /**
     * The last fifth of the innings, when batters attack because wickets lost then cost few runs. The field is set as
     * in the middle overs, so the odds of a ball are unchanged; it's the batters' approach that differs.
     */
    DEATH_OVERS("Death overs", "Wickets matter less now, so batters go for their shots."),
    /**
     * A Test, which has no fielding restrictions and no phases.
     */
    NONE(null, null);

    private final String label;
    private final String detail;

    InningsPhase(String label, String detail) {
        this.label = label;
        this.detail = detail;
    }

    /**
     * @return e.g. {@code "Powerplay"}, or {@code null} for {@link #NONE}
     */
    public String label() {
        return label;
    }

    /**
     * @return what the phase does to the batting, in a sentence, or {@code null} for {@link #NONE}
     */
    public String detail() {
        return detail;
    }

    /**
     * The phase of the over after {@code oversBowled} finished ones: the next over, or the one in progress if one is.
     * The powerplay and the death overs can't overlap, however short the innings: they're at opposite ends, and
     * between them never more than half of it.
     *
     * @param maxOvers    the most overs the innings can last, which is less than the format's in a shortened chase
     * @param oversBowled how many overs of the innings have been finished
     */
    public static InningsPhase of(MatchType type, int maxOvers, int oversBowled) {
        if (type.isMultiDay()) {
            return NONE;
        }
        if (oversBowled < powerplayOvers(type, maxOvers)) {
            return POWERPLAY;
        }
        return maxOvers - oversBowled <= deathOvers(maxOvers) ? DEATH_OVERS : MIDDLE_OVERS;
    }

    /**
     * How many overs the powerplay lasts: the first 10 of a 50-over innings and the first 6 of a T20. A shortened
     * innings has a powerplay in proportion, rounded down.
     */
    static int powerplayOvers(MatchType type, int maxOvers) {
        int full = switch (type) {
            case TEST -> 0;
            case FIFTY_OVER -> 10;
            case TWENTY_OVER -> 6;
        };
        return full == 0 ? 0 : (int) ((long) maxOvers * full / type.getMaxOvers());
    }

    /**
     * How many overs the death lasts: the last fifth of the innings, and always at least the last over.
     */
    static int deathOvers(int maxOvers) {
        return Math.max(1, maxOvers / 5);
    }
}
