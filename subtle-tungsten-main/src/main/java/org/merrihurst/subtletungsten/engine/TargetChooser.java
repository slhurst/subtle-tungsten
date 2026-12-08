package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

/**
 * The rulebook for where a bowler aims. It draws no random numbers, so the same situation always gets the same plan.
 */
public final class TargetChooser {

    /** A seamer slower than this can't trouble anyone by bowling short. */
    static final int SHORT_BALL_MPH = 80;

    /**
     * How far a batter's short-ball ability must be below their overall rating before bowlers go after it.
     */
    static final int SHORT_BALL_WEAKNESS = 10;

    private TargetChooser() {
    }

    /**
     * A spinner always bowls their stock ball: a good length, which at their speed is fuller than a seamer's, on the
     * line that lets it turn past the edge or back into the stumps. A seamer bowls a good length in the off channel
     * unless, in this order of preference, it's the death (yorkers are hardest to hit), the batter is weak against the
     * short ball, or the new ball is swinging (so it's pitched up to give it time to).
     */
    public static BowlingPlan choose(BowlingSituation situation) {
        BowlingAttributes bowling = situation.bowler().bowlingAttributes();
        BattingAttributes batting = situation.batter().battingAttributes();
        BattingHand hand = batting.hand();
        // A right-arm seamer goes round the wicket to a left-hander, to stop the ball angling harmlessly across them
        Angle angle = !bowling.style().isSpin() && bowling.arm() == BowlingArm.RIGHT && hand == BattingHand.LEFT
                ? Angle.ROUND_THE_WICKET
                : Angle.OVER_THE_WICKET;

        Length length = Length.GOOD;
        Line line = Line.OFF_CHANNEL;
        if (bowling.style().isSpin()) {
            if (bowling.turnsAwayFrom(hand)) {
                line = Line.STUMPS;
            }
        } else if (situation.phase() == InningsPhase.DEATH_OVERS) {
            length = Length.YORKER;
            line = Line.STUMPS;
        } else if (bowling.speedInMph() >= SHORT_BALL_MPH
                && batting.overallRating() - batting.shortBallAbility() >= SHORT_BALL_WEAKNESS) {
            length = Length.SHORT;
            line = Line.STUMPS;
        } else if (situation.ballAge() < AttributeBasedBallCalculator.NEW_BALL_OVERS
                && situation.weather().sky() == Weather.Sky.OVERCAST) {
            length = Length.FULL;
        }
        return new BowlingPlan(angle,
                PitchSpot.forBatter(length.middleM(bowling.speedInMph()), line.middleOffsideCm(), hand));
    }
}
