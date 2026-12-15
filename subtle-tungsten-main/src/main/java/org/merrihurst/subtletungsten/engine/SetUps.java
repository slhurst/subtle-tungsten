package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.List;

/**
 * The rulebook for how a bowler sets a batter up over a few balls of an over, which is part of where they aim (see
 * {@link TargetChooser}). Only the balls to the same batter since the other batter last faced count, as a single breaks
 * the spell. It reads them from where they were aimed, which is saved with each ball, so a plan carries on the same
 * whether the over is played through or picked up again after a save. Like {@link TargetChooser}, it draws no random
 * numbers.
 * <ul>
 *     <li>A seamer who has just bowled the batter a short ball follows it with a yorker, at feet that the short ball
 *     has pushed back.</li>
 *     <li>A seamer swinging the ball, after two in the off channel that swing as it usually does, bowls one on the
 *     same spot that swings the other way: the one that comes back.</li>
 *     <li>A spinner, after balls that turn, bowls one where the stock ball goes that skids on rather than turning.</li>
 * </ul>
 * A bowler springs only one set-up on a batter in a run of balls to them, as a batter who has seen one is waiting for
 * the next.
 */
public final class SetUps {

    /** How many balls it takes to set a batter up for the one that swings the other way, or goes straight on. */
    static final int SET_UP_BALLS = 2;

    private SetUps() {
    }

    /**
     * @return the ball the earlier ones of the over have set up for the batter, or {@link SetUp.Kind#NONE} if they
     * haven't set up any, or have already sprung the one they did
     */
    static SetUp.Kind next(BowlingSituation situation) {
        List<PitchSpot> aimedAt = situation.aimedAt();
        BowlingAttributes bowling = situation.bowler().bowlingAttributes();
        // Each earlier ball was planned by these rules from the balls before it, so whether one of them sprang a
        // set-up can be worked out again rather than saved. The rules read nothing but the aims, the bowler, the
        // batter and the ball's age (the over's, as a ball is only changed between overs), none of which changes
        // within a run of balls to one batter, and not the field, which the user can change mid-over. A stock ball
        // that looks like a set-up ball is one: the batter can't tell why it was bowled there either
        for (int i = 0; i < aimedAt.size(); i++) {
            if (setUpAfter(aimedAt.subList(0, i), bowling, situation) != SetUp.Kind.NONE) {
                return SetUp.Kind.NONE;
            }
        }
        return setUpAfter(aimedAt, bowling, situation);
    }

    /**
     * @return the ball that these balls, if none of them sprang a set-up, set up
     */
    private static SetUp.Kind setUpAfter(List<PitchSpot> aimedAt, BowlingAttributes bowling,
                                         BowlingSituation situation) {
        if (aimedAt.isEmpty()) {
            return SetUp.Kind.NONE;
        }
        int speed = bowling.speedInMph();
        if (bowling.style().isSpin()) {
            return aimedAt.size() == SET_UP_BALLS ? SetUp.Kind.STRAIGHT_ON : SetUp.Kind.NONE;
        }
        if (Length.of(aimedAt.getLast(), speed) == Length.SHORT) {
            return SetUp.Kind.FULL_AFTER_SHORT;
        }
        if (aimedAt.size() != SET_UP_BALLS || !swings(bowling, situation.ballAge())) {
            return SetUp.Kind.NONE;
        }
        BattingHand hand = situation.batter().battingAttributes().hand();
        for (PitchSpot spot : aimedAt) {
            if (Line.of(spot, hand) != Line.OFF_CHANNEL) {
                return SetUp.Kind.NONE;
            }
        }
        return SetUp.Kind.THE_OTHER_WAY;
    }

    /**
     * @param stock the plan for the ball had nothing been set up, whose angle the bowler keeps so as not to give the
     *              game away
     * @return the plan for the ball a set-up has set up: a yorker at the stumps after the short ball, and otherwise the
     * stock ball's target, as the earlier balls have taught the batter to expect it there, but moving the other way
     */
    static BowlingPlan plan(SetUp.Kind kind, BowlingPlan stock, BowlingSituation situation) {
        if (kind == SetUp.Kind.NONE) {
            throw new IllegalArgumentException("Nothing has been set up");
        }
        if (kind != SetUp.Kind.FULL_AFTER_SHORT) {
            return new BowlingPlan(stock.angle(), stock.target(), kind);
        }
        int speed = situation.bowler().bowlingAttributes().speedInMph();
        return new BowlingPlan(stock.angle(), PitchSpot.forBatter(Length.YORKER.middleM(speed),
                Line.STUMPS.middleOffsideCm(), situation.batter().battingAttributes().hand()), kind);
    }

    /**
     * @return whether the ball swings enough for a batter to come to expect which way: a newish one, or an old one
     * reversing for the quickest, as {@code Delivering} swings it
     */
    private static boolean swings(BowlingAttributes bowling, int ballAge) {
        boolean quick = bowling.style() == BowlingStyle.FAST || bowling.style() == BowlingStyle.FAST_MEDIUM;
        return ballAge < AttributeBasedBallCalculator.NEW_BALL_OVERS
                || (quick && ballAge > AttributeBasedBallCalculator.REVERSE_SWING_FROM);
    }
}
