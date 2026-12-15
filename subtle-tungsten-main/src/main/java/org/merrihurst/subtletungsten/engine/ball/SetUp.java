package org.merrihurst.subtletungsten.engine.ball;

import java.util.Objects;

/**
 * The ball a bowler has been setting the batter up for over the balls before it, and how likely the batter is to see
 * it coming (see {@code SetUpReader}). Only the attribute-based calculator models it: a batter who reads it plays it on
 * its merits and is better placed to score off it, and one who doesn't is more likely to be out to it.
 * <p>
 * Whether the batter reads it is weighed rather than drawn, so that it takes no number from any generator: the edges
 * are what reading it is worth times the chance they do, and what being fooled is worth times the chance they don't.
 *
 * @param kind       the ball the earlier ones set up, or {@link Kind#NONE} for an ordinary ball
 * @param readChance the chance that the batter reads it, from 0 to 1
 */
public record SetUp(Kind kind, double readChance) {

    /** An ordinary ball, which changes nothing. */
    public static final SetUp NONE = new SetUp(Kind.NONE, 0);

    /**
     * What a batter fooled by the ball loses from their survival edge, in rating points. It's about what a ball that
     * keeps low costs them (see {@code LandingEffect}), as each beats a batter playing for something else.
     */
    static final double FOOLED_SURVIVAL = -8;

    /** What a batter who reads the ball adds to their survival edge, as they're ready for it. */
    static final double READ_SURVIVAL = 6;

    /** What a batter who reads the ball adds to their scoring edge, as they're waiting for it. */
    static final double READ_SCORING = 6;

    public SetUp {
        Objects.requireNonNull(kind, "kind");
        if (!(readChance >= 0 && readChance <= 1)) {
            throw new IllegalArgumentException("A chance must be from 0 to 1: " + readChance);
        }
    }

    /**
     * The ball some earlier ones set up.
     */
    public enum Kind {
        /** An ordinary ball, set up by nothing. */
        NONE,
        /** After two that swing one way, full at the stumps swinging the other: the one that comes back. */
        THE_OTHER_WAY,
        /** After a short ball has pushed the batter back, a yorker. */
        FULL_AFTER_SHORT,
        /** After two that turn, a quicker, fuller one at the stumps that goes straight on. */
        STRAIGHT_ON
    }

    /**
     * @return what the set-up adds to the batter's survival edge, in rating points
     */
    double survivalEdge() {
        return kind == Kind.NONE ? 0 : readChance * READ_SURVIVAL + (1 - readChance) * FOOLED_SURVIVAL;
    }

    /**
     * @return what the set-up adds to the batter's scoring edge, in rating points
     */
    double scoringEdge() {
        return kind == Kind.NONE ? 0 : readChance * READ_SCORING;
    }
}
