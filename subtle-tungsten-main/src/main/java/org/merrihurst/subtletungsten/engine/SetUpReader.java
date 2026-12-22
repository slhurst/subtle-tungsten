package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.util.Objects;

/**
 * The rulebook for how likely a batter is to read the ball a bowler has been setting them up for (see {@link SetUps}).
 * A calm batter, a good one against that kind of ball and one who has been in a while all see it coming more often.
 * It draws no random numbers: the chance is weighed into the ball's odds (see {@link SetUp}).
 */
public final class SetUpReader {

    /** The chance that a batter of 50 in each ability that counts, new to the crease, reads it. */
    static final double BASE_CHANCE = 0.45;

    /** What each point of composure above 50 adds to the chance, or below it takes away. */
    static final double PER_COMPOSURE_POINT = 0.004;

    /** What each point of the ability the ball tests above 50 adds to the chance, or below it takes away. */
    static final double PER_ABILITY_POINT = 0.004;

    /**
     * What each point of a spinner's variation above their overall rating takes off the chance, or below it adds, as
     * the one that goes straight on is harder to pick from a hand that hides it.
     */
    static final double PER_VARIATION_POINT = 0.004;

    /** What a set batter adds to the chance, from having watched the bowler for a while. */
    static final double SET = 0.1;

    /** How many balls a batter takes to have seen enough of the bowling to get the full {@link #SET}. */
    static final int SET_BALLS = 30;

    /** The chance is kept between this and 1 less it, as nobody always reads a bowler, or never does. */
    static final double LEAST_CHANCE = 0.1;

    private SetUpReader() {
    }

    /**
     * @param kind       the ball the batter has been set up for
     * @param batting    the batter's abilities, of which their composure and the one the ball tests count: against
     *                   seam for the one that comes back, the short ball for the yorker after it, and spin for the one
     *                   that goes straight on
     * @param ballsFaced how many balls the batter has faced this innings
     * @param bowling    the bowler's, whose {@linkplain BowlingAttributes#variation() variation} hides the ball: a gap of
     *                   zero, as every seamer's is, changes nothing
     * @return what the batter makes of the ball: {@link SetUp#NONE} for an ordinary one
     */
    public static SetUp read(SetUp.Kind kind, BattingAttributes batting, int ballsFaced, BowlingAttributes bowling) {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(batting, "batting");
        Objects.requireNonNull(bowling, "bowling");
        if (kind == SetUp.Kind.NONE) {
            return SetUp.NONE;
        }
        // Every kind listed, so that a new one can't be read against the wrong ability without the compiler saying
        int ability = switch (kind) {
            case THE_OTHER_WAY -> batting.seamAbility();
            case FULL_AFTER_SHORT -> batting.shortBallAbility();
            case STRAIGHT_ON -> batting.spinAbility();
            case NONE -> throw new IllegalStateException("Already returned for an ordinary ball");
        };
        double chance = BASE_CHANCE + (batting.composure() - 50) * PER_COMPOSURE_POINT
                + (ability - 50) * PER_ABILITY_POINT + SET * Math.min(1.0, (double) ballsFaced / SET_BALLS);
        int variation = bowling.variation() - bowling.overallRating();
        // Left alone without a gap, so that the chance is the sum it was before variation counted
        if (variation != 0) {
            chance -= variation * PER_VARIATION_POINT;
        }
        return new SetUp(kind, Math.clamp(chance, LEAST_CHANCE, 1 - LEAST_CHANCE));
    }
}
