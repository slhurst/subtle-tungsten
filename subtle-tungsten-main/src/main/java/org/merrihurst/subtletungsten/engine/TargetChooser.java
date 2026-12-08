package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.util.Optional;
import java.util.stream.Stream;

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

    /** Rough shallower than this isn't worth changing the stock ball for. */
    static final double ROUGH_WORTH_AIMING_AT = 0.15;

    private TargetChooser() {
    }

    /**
     * A spinner aims at deep enough rough outside the batter's off stump, going round the wicket or over it so as to
     * bowl from that side; otherwise at an open crack, or failing that a patch known to keep low or kick; otherwise they bowl their stock ball: a good length, which at
     * their speed is fuller than a seamer's, on the line that lets it turn past the edge or back into the stumps. A
     * seamer bowls a good length in the off channel unless, in this order of preference, it's the death (yorkers are
     * hardest to hit), the batter is weak against the short ball, there's a crack or known patch to hit, or the new ball is swinging
     * (so it's pitched up to give it time to).
     */
    public static BowlingPlan choose(BowlingSituation situation) {
        BowlingAttributes bowling = situation.bowler().bowlingAttributes();
        BattingAttributes batting = situation.batter().battingAttributes();
        BattingHand hand = batting.hand();
        // A right-arm seamer goes round the wicket to a left-hander, to stop the ball angling harmlessly across them
        Angle angle = !bowling.style().isSpin() && bowling.arm() == BowlingArm.RIGHT && hand == BattingHand.LEFT
                ? Angle.ROUND_THE_WICKET
                : Angle.OVER_THE_WICKET;

        if (bowling.style().isSpin()) {
            Optional<Footmarks.Rough> rough = situation.rough().stream()
                    .filter(r -> worthAimingAt(r, hand))
                    .findFirst();
            if (rough.isPresent()) {
                PitchSpot centre = rough.get().centre();
                return new BowlingPlan(angleFrom(bowling.arm(), centre.lineCm()), centre);
            }
        }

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
        // Yorkers and short balls are bowled for what they are, whatever is on a good length
        if (length != Length.YORKER && length != Length.SHORT) {
            Optional<PitchSpot> blemish = Stream.concat(situation.cracks().stream(), situation.patches().stream())
                    .map(PitchArea::centre)
                    .filter(spot -> worthHitting(spot, bowling, hand))
                    .findFirst();
            if (blemish.isPresent()) {
                return new BowlingPlan(angle, blemish.get());
            }
        }
        return new BowlingPlan(angle,
                PitchSpot.forBatter(length.middleM(bowling.speedInMph()), line.middleOffsideCm(), hand));
    }

    /**
     * @return whether rough is deep enough, and far enough outside this batter's off stump, for a spinner to aim at
     */
    static boolean worthAimingAt(Footmarks.Rough rough, BattingHand hand) {
        return rough.depth() >= ROUGH_WORTH_AIMING_AT
                && rough.centre().offsideCm(hand) > PitchSpot.HALF_STUMPS_CM;
    }

    /**
     * @return whether a ball landing there would still ask something of the batter: about a good length, and on the
     * stumps or just outside off
     */
    private static boolean worthHitting(PitchSpot spot, BowlingAttributes bowling, BattingHand hand) {
        Length length = Length.of(spot, bowling.speedInMph());
        Line line = Line.of(spot, hand);
        return (length == Length.FULL || length == Length.GOOD || length == Length.BACK_OF_LENGTH)
                && (line == Line.STUMPS || line == Line.OFF_CHANNEL);
    }

    /**
     * @return the angle that has the bowler release the ball on the same side of the stumps as a line, which for a
     * right-armer over the wicket is their left
     */
    private static Angle angleFrom(BowlingArm arm, double lineCm) {
        return (arm == BowlingArm.RIGHT) == (lineCm < 0) ? Angle.OVER_THE_WICKET : Angle.ROUND_THE_WICKET;
    }
}
