package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.List;

/**
 * The rulebook for where a bowler aims. It draws no random numbers, so the same situation always gets the same plan.
 */
public final class TargetChooser {

    /**
     * A seamer slower than this can't trouble anyone by bowling short, so doesn't, whatever the field. It's a man's
     * speed: a woman is judged by how quick she is among women (see {@code BowlingAttributes.speedAsMensInMph}).
     */
    static final int SHORT_BALL_MPH = 80;

    /**
     * A batter rated below this is a tail-ender, whom a quick bowler bounces whatever the field: they're there to
     * bowl, and few of them have the technique to play a bouncer at pace.
     */
    static final int TAIL_RATING = 40;

    /** Square leg's angle, from straight past the bowler: a fielder this far round or further is square or behind. */
    private static final int SQUARE_LEG_ANGLE = -90;

    /**
     * A field with at least this many of its nine on the leg side is set for a ball at the stumps or the pads. It's
     * fewer than {@link #OFF_SIDE_FIELD} because the usual field already leans to the off side, so it takes fewer on
     * the leg side to say something.
     */
    static final int LEG_SIDE_FIELD = 6;

    /** A field with at least this many of its nine on the off side is set for a ball wider of the stumps. */
    static final int OFF_SIDE_FIELD = 7;

    /** Rough shallower than this isn't worth changing the stock ball for. */
    static final double ROUGH_WORTH_AIMING_AT = 0.15;

    /**
     * How far inside the off-side wide line, in centimetres, rough must be for a spinner to aim at it: about twice
     * what a spinner usually turns it, as the ball may land wider than aimed and turn away from there.
     */
    static final double ROUGH_CLEAR_OF_WIDE_LINE_CM = 25;

    private TargetChooser() {
    }

    /**
     * A spinner aims at deep enough rough outside the batter's off stump, going round the wicket or over it so as to
     * bowl from that side, and wide of the crease; otherwise at an open crack, or failing that a patch known to keep
     * low or kick; otherwise they bowl their stock ball: a good length, which at their speed is fuller than a seamer's,
     * on the line that lets it turn past the edge or back into the stumps. A seamer bowls a good length in the off
     * channel unless, in this order of preference: they're quick enough to bowl the short ball, have bouncers left in
     * the over (see {@link BowlingSituation#bouncersLeft()}), and either the field is set for it or the batter is a
     * tail-ender; it's the death (yorkers are hardest to hit); they're that quick and bowling at a tail-ender, with
     * their bouncers used up, when they pitch it up at the stumps; there's a crack or known patch to hit; or the new
     * ball is swinging (so it's pitched up to give it time to). A bouncer beyond the format's allowance is a no-ball,
     * so a bowler with none left doesn't aim one, whatever the field.
     * <p>
     * Bowlers bowl to their field: it's how the captain tells them the plan. Besides the short ball, a field packed on
     * one side moves the stock ball's line a step towards it, so that the shots it invites go where the fielders are.
     * None of the presets is packed enough to. Whether a batter is worth bouncing is the captain's call, in setting the
     * field, rather than the bowler's, except for a tail-ender, whom any quick bowler softens up.
     * <p>
     * A bowler who has got the batter out before, mostly bowled or lbw (see {@code Dismissals.atTheStumps}), bowls
     * their stock ball at the stumps.
     * <p>
     * A bowler who has set the batter up over the over's earlier balls bowls the ball they were setting them up for
     * instead (see {@link SetUps}). Otherwise they may bowl one of their variations where the stock ball would have
     * gone (see {@link VariationChooser}).
     */
    public static BowlingPlan choose(BowlingSituation situation) {
        BowlingPlan stock = stock(situation);
        SetUp.Kind setUp = SetUps.next(situation);
        return setUp == SetUp.Kind.NONE ? stock.withVariation(VariationChooser.choose(situation, stock))
                : SetUps.plan(setUp, stock, situation);
    }

    /**
     * @return the plan for a ball that nothing has set up
     */
    private static BowlingPlan stock(BowlingSituation situation) {
        BowlingAttributes bowling = situation.bowler().bowlingAttributes();
        BattingHand hand = situation.batter().battingAttributes().hand();
        // A right-arm seamer goes round the wicket to a left-hander, to stop the ball angling harmlessly across them,
        // and so does a right-arm off-spinner, so that the ball turning away from the bat comes in at the pads first
        Angle angle = bowling.arm() == BowlingArm.RIGHT && hand == BattingHand.LEFT
                && (!bowling.style().isSpin() || bowling.style() == BowlingStyle.FINGER_SPIN)
                ? Angle.ROUND_THE_WICKET
                : Angle.OVER_THE_WICKET;

        if (bowling.style().isSpin()) {
            // By index here and for the blemishes below, as a plan is made for every ball
            List<Footmarks.Rough> roughs = situation.rough();
            for (int i = 0; i < roughs.size(); i++) {
                if (worthAimingAt(roughs.get(i), hand, situation.wideLines())) {
                    PitchSpot centre = roughs.get(i).centre();
                    return new BowlingPlan(angleFrom(bowling.arm(), centre.lineCm()), centre);
                }
            }
        }

        // After the rough, as a spinner aims at deep enough rough whatever the field
        Field field = switch (situation.field()) {
            case FieldEffect.Standard() -> FieldPreset.STANDARD.field(situation.phase(), bowling.style());
            case FieldEffect.Placed(Field placed) -> placed;
        };
        Length length = Length.GOOD;
        Line line = Line.OFF_CHANNEL;
        boolean quick = bowling.speedAsMensInMph(situation.category()) >= SHORT_BALL_MPH;
        if (bowling.style().isSpin()) {
            if (bowling.turnsAwayFrom(hand) || situation.history().atTheStumps()) {
                line = Line.STUMPS;
            }
        } else if (quick && situation.bouncersLeft() > 0 && (isSetForTheShortBall(field) || isTailEnder(situation))) {
            length = Length.SHORT;
            line = Line.STUMPS;
        } else if (situation.phase() == InningsPhase.DEATH_OVERS) {
            length = Length.YORKER;
            line = Line.STUMPS;
        } else if (quick && isTailEnder(situation)) {
            // With the bouncers used up, the ball that follows them is pitched up at the stumps, to a batter pushed
            // back onto the back foot
            length = Length.FULL;
            line = Line.STUMPS;
        } else if (situation.ballAge() < AttributeBasedBallCalculator.NEW_BALL_OVERS
                && (situation.weather().sky() == Weather.Sky.OVERCAST
                || situation.weather().light().underLights())) {
            length = Length.FULL;
        }
        // Only the line, so that whatever length the ball calls for, it's the stumps they go for
        if (length != Length.SHORT && situation.history().atTheStumps()) {
            line = Line.STUMPS;
        }
        // Yorkers and short balls are bowled for what they are, whatever is on a good length
        if (length != Length.YORKER && length != Length.SHORT) {
            PitchSpot blemish = worthHitting(situation.cracks(), bowling, hand);
            if (blemish == null) {
                blemish = worthHitting(situation.patches(), bowling, hand);
            }
            if (blemish != null) {
                return new BowlingPlan(angle, blemish);
            }
            line = towards(field, line);
        }
        return new BowlingPlan(angle,
                PitchSpot.forBatter(length.middleM(bowling.speedInMph()), line.middleOffsideCm(), hand));
    }

    /**
     * @return whether the batter is a tail-ender, rated below {@link #TAIL_RATING}
     */
    static boolean isTailEnder(BowlingSituation situation) {
        return situation.batter().battingAttributes().overallRating() < TAIL_RATING;
    }

    /**
     * @return whether a field has the catchers and boundary riders to make a short ball pay: someone close on the leg
     * side for the fend, and two out at square or behind it for the hook and pull
     */
    static boolean isSetForTheShortBall(Field field) {
        // Angles are negative to the leg side, so square leg's -90 and anything finer is square or behind
        return field.count(p -> p.isLegSide() && p.depth() == Depth.CLOSE) >= 1
                && field.count(p -> p.isLegSide() && p.depth() == Depth.DEEP && p.angle() <= SQUARE_LEG_ANGLE) >= 2;
    }

    /**
     * @return a stock line, on the stumps or in the off channel, a step towards the side the field is packed on, if
     * it's packed on one: from the off channel to the stumps, or the stumps to the pads, for a packed leg side, and
     * from the stumps to the off channel for a packed off side. It goes no wider than the off channel or the pads,
     * from which the batter can still be got out. No position is dead straight, so every fielder not on the leg side
     * is on the off side.
     */
    static Line towards(Field field, Line stock) {
        return switch (packedSide(field)) {
            case LEG -> stock == Line.OFF_CHANNEL ? Line.STUMPS : Line.LEG;
            case OFF -> stock == Line.STUMPS ? Line.OFF_CHANNEL : stock;
            case NEITHER -> stock;
        };
    }

    /** Which side of the wicket a field is packed on, if either. */
    enum Packed {
        OFF, LEG, NEITHER
    }

    /**
     * @return the side with at least {@link #LEG_SIDE_FIELD} on the leg side or {@link #OFF_SIDE_FIELD} on the off,
     * which the bowler bowls towards and the batter reads (see {@link FieldReader})
     */
    static Packed packedSide(Field field) {
        int legSide = field.count(Position::isLegSide);
        if (legSide >= LEG_SIDE_FIELD) {
            return Packed.LEG;
        }
        return field.positions().size() - legSide >= OFF_SIDE_FIELD ? Packed.OFF : Packed.NEITHER;
    }

    /**
     * Limited-overs umpires call wides strictly enough that the rough outside the off stump is out of bounds there:
     * spinners who aimed at it in the second innings of a T20 gave away nearly six extras an over.
     *
     * @return whether rough is deep enough, and far enough outside this batter's off stump, for a spinner to aim at,
     * yet far enough inside the format's off-side wide line that a ball landing a little wider, or turning away from
     * there, isn't called wide
     */
    static boolean worthAimingAt(Footmarks.Rough rough, BattingHand hand, WideLines wideLines) {
        double offside = rough.centre().offsideCm(hand);
        return rough.depth() >= ROUGH_WORTH_AIMING_AT
                && offside > PitchSpot.HALF_STUMPS_CM
                && offside <= wideLines.offsideCm() - ROUGH_CLEAR_OF_WIDE_LINE_CM;
    }

    /**
     * @return the middle of the first of the areas worth hitting, or {@code null} if none is
     */
    private static PitchSpot worthHitting(List<PitchArea> areas, BowlingAttributes bowling, BattingHand hand) {
        for (int i = 0; i < areas.size(); i++) {
            PitchSpot centre = areas.get(i).centre();
            if (worthHitting(centre, bowling, hand)) {
                return centre;
            }
        }
        return null;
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
     * From wide of the crease on the rough's side, the ball comes into the rough at an angle that carries on towards
     * the batter's pads, so one that turns from it threatens the stumps and one that doesn't the pads. It costs a
     * little accuracy (see {@code Delivering}).
     *
     * @return the angle that has the bowler release the ball wide of the crease on the same side of the stumps as a
     * line, which for a right-armer over the wicket is their left
     */
    private static Angle angleFrom(BowlingArm arm, double lineCm) {
        return Angle.of((arm == BowlingArm.RIGHT) == (lineCm < 0), true);
    }
}
