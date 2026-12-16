package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.NEW_BALL_OVERS;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.REVERSE_SWING_BUILDS_OVER;
import static org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator.REVERSE_SWING_FROM;

/**
 * The chances of each common way of getting out, in percent, given who's bowling, how the batter is playing, the
 * format, the pitch and the ball. They share the 99 rolls out of 100 that aren't a rare dismissal, and caught takes
 * whatever the others leave. Averaged over a typical Test, with seam bowling most of the overs, they come out close to
 * the real mix: about 59% caught, 18% bowled, 17% LBW, 3% run out and 2% stumped. A neutral batter in a Test on a
 * {@link PitchAttributes#MIDWAY} pitch with a ball {@link AttributeBasedBallCalculator#NEW_BALL_OVERS} overs old gets
 * the mix there was before the format, the seam, the turn and the ball counted.
 *
 * @param bowled  the chance of being bowled
 * @param lbw     the chance of being out LBW
 * @param stumped the chance of being stumped
 * @param runOut  the chance of being run out
 */
record DismissalMix(double bowled, double lbw, double stumped, double runOut) {

    /** The rolls out of 100 shared by the common dismissals; the last one is a rare dismissal. */
    static final int COMMON_ROLLS = 99;

    /**
     * The rolls always left to catches however a ball landed, as the factors for a landing multiply together and could
     * otherwise claim more than there are. A poor runner's extra run outs then take their share of these too.
     */
    static final double LEAST_CAUGHT_ROLLS = 5;

    /**
     * How much more often the ball beats the bat and hits the stumps or pads per point of
     * {@link PitchAttributes#unevenBounce()} above a midway pitch's, or less often per point below. That's 15% per 25
     * points, so a {@link PitchAttributes#WORN} pitch gives 15% more bowleds and LBWs than a midway one, and a
     * {@link PitchAttributes#FRESH} one 15% fewer.
     */
    static final double BEATEN_PER_BOUNCE_POINT = 0.006;

    /**
     * How much more often a spinner bowls or traps the batter per point of {@link PitchAttributes#spin()} above a
     * midway pitch's, or less often per point below: on a turning pitch the ball that skids straight on beats a batter
     * playing for turn. A {@link PitchAttributes#WORN} pitch gives a spinner 12% more bowleds and LBWs than a midway
     * one, on top of what its uneven bounce gives every bowler, and a {@link PitchAttributes#FRESH} one 12% fewer.
     */
    static final double SPIN_BEATEN_PER_TURN_POINT = 0.004;

    /**
     * How much less often a seamer bowls or traps the batter per point of {@link PitchAttributes#seamMovement()} above
     * a midway pitch's, or more often per point below: a ball that moves off the seam finds the edge rather than the
     * stumps, so more go to the keeper and slips. A {@link PitchAttributes#FRESH} pitch takes 10% off a seamer's
     * bowleds and LBWs, and a {@link PitchAttributes#WORN} one adds 10%.
     */
    static final double EDGED_PER_SEAM_POINT = 0.004;

    /**
     * The share of a seamer's bowleds and LBWs that a brand-new ball turns into catches behind the wicket, as it swings
     * and bounces past the bat's edge. It fades evenly to nothing by the time the ball is
     * {@link AttributeBasedBallCalculator#NEW_BALL_OVERS} overs old, as the new ball's help to seamers does.
     */
    static final double NEW_BALL_EDGES = 0.25;

    /**
     * How many more bowleds and LBWs a fast or fast-medium bowler gets once the old ball reverse swings fully, as the
     * late inswinger and the yorker beat the bat. It builds over the same overs as reverse swing's help to the bowler.
     */
    static final double REVERSE_SWING_BEATEN = 0.15;

    /**
     * How much less often a batter is LBW per unit of the format's shot-making, which is how much more than in a Test
     * staying in depends on aggressive ability (see {@link AttributeBasedBallCalculator#aggression}): 0.3 in a
     * 50-over match and 0.6 in a T20. Batters there move around the crease and play at more balls rather than padding
     * them away, so the LBWs mostly become catches. A T20 has about half a Test's LBWs, as in real cricket. Bowleds
     * stay about as common, as the batter who swings and misses is still bowled.
     */
    static final double FEWER_LBW_PER_SHOT = 0.8;

    /**
     * The stumpings a pace bowler gets with the keeper standing up, out of the {@link #COMMON_ROLLS}: a few, as a
     * batter who leaves the crease to a seamer is rarely beaten by enough. The usual mix gives a medium pacer one, as
     * keepers stand up to them only now and then.
     */
    static final double STUMPED_STANDING_UP = 3;

    static DismissalMix of(BowlingStyle style, BattingAggression aggression, PitchAttributes pitch) {
        return of(style, aggression, pitch, MatchType.TEST, NEW_BALL_OVERS);
    }

    /**
     * @param ballAge how many overs old the ball is (see {@link MatchType#ballAge})
     */
    static DismissalMix of(BowlingStyle style, BattingAggression aggression, PitchAttributes pitch,
                           MatchType matchType, int ballAge) {
        return of(style, aggression, pitch, matchType, ballAge, KeeperStance.USUAL);
    }

    /**
     * @param stance where the keeper stands to a pace bowler: up, they can stump the batter, as a keeper back can't
     */
    static DismissalMix of(BowlingStyle style, BattingAggression aggression, PitchAttributes pitch,
                           MatchType matchType, int ballAge, KeeperStance stance) {
        // Fast bowlers hit the stumps more often and, with the keeper standing back, never get stumpings. Spinners
        // draw the batter forward, so they get stumpings and more catches and LBWs but hit the stumps less. The keeper
        // only occasionally stands up to medium pace.
        DismissalMix mix = switch (style) {
            case FAST, FAST_MEDIUM -> new DismissalMix(21, 16, 0, 3);
            case MEDIUM_FAST -> new DismissalMix(19, 16, 0, 3);
            case MEDIUM -> new DismissalMix(17, 16, 1, 3);
            case FINGER_SPIN -> new DismissalMix(12, 18, 6, 3);
            case WRIST_SPIN -> new DismissalMix(11, 17, 8, 3);
        };
        // Taken from the catches, as caught takes whatever the others leave, so how many wickets fall stays the same
        if (!style.isSpin() && stance != KeeperStance.USUAL) {
            mix = new DismissalMix(mix.bowled, mix.lbw, stance == KeeperStance.UP ? STUMPED_STANDING_UP : 0,
                    mix.runOut);
        }
        // An attacking batter plays more shots, so more get caught or leave the crease and get stumped, fewer balls
        // are left to hit the stumps or pads, and more risky singles get them run out. A defending one is the
        // opposite.
        mix = switch (aggression) {
            case ATTACK -> mix.scaled(0.85, 0.75, 1.5, 1.5);
            case NEUTRAL -> mix;
            case DEFEND -> mix.scaled(1.2, 1.3, 0.5, 0.75);
        };
        double shots = AttributeBasedBallCalculator.aggression(matchType)
                - AttributeBasedBallCalculator.aggression(MatchType.TEST);
        mix = mix.scaled(1, 1 - shots * FEWER_LBW_PER_SHOT, 1, 1);
        double beaten = 1 + (pitch.unevenBounce() - PitchAttributes.MIDWAY.unevenBounce()) * BEATEN_PER_BOUNCE_POINT;
        if (style.isSpin()) {
            beaten *= 1 + (pitch.spin() - PitchAttributes.MIDWAY.spin()) * SPIN_BEATEN_PER_TURN_POINT;
        } else {
            beaten *= 1 - (pitch.seamMovement() - PitchAttributes.MIDWAY.seamMovement()) * EDGED_PER_SEAM_POINT;
            beaten *= 1 - NEW_BALL_EDGES * Math.clamp(1 - ballAge / (double) NEW_BALL_OVERS, 0, 1);
            if (style == BowlingStyle.FAST || style == BowlingStyle.FAST_MEDIUM) {
                beaten *= 1 + REVERSE_SWING_BEATEN
                        * Math.clamp((ballAge - REVERSE_SWING_FROM) / (double) REVERSE_SWING_BUILDS_OVER, 0, 1);
            }
        }
        return mix.scaled(beaten, beaten, 1, 1);
    }

    /**
     * @param runOutBy how many times as likely as usual this batter is to be run out (see
     *                 {@link Running#runOutRisk})
     * @return how many times as many wickets fall in the common ways with the run outs scaled by that, as the other
     * dismissals stay as likely as they were
     */
    double wicketsWithRunOuts(double runOutBy) {
        return 1 + runOut * (runOutBy - 1) / COMMON_ROLLS;
    }

    /**
     * @return the mix among the wickets of a batter run out {@code runOutBy} times as often as usual. Taken with the
     * {@link #wicketsWithRunOuts change in how many wickets fall}, only the chance of a run out changes.
     */
    DismissalMix withRunOuts(double runOutBy) {
        // Left alone for a usual runner, so that no rounding can change which dismissal a seeded roll gives
        if (runOutBy == 1) {
            return this;
        }
        double share = 1 / wicketsWithRunOuts(runOutBy);
        return scaled(share, share, share, runOutBy * share);
    }

    /**
     * @return this mix with the bowled, LBW and stumped chances multiplied by what the ball's landing makes of them,
     * scaled back together if that would leave fewer than {@link #LEAST_CAUGHT_ROLLS} for catches. Run outs stay as
     * they were, and with every factor 1 so does everything else.
     */
    DismissalMix landed(double bowledBy, double lbwBy, double stumpedBy) {
        DismissalMix landed = scaled(bowledBy, lbwBy, stumpedBy, 1);
        double claimed = landed.bowled + landed.lbw + landed.stumped;
        double most = COMMON_ROLLS - runOut - LEAST_CAUGHT_ROLLS;
        if (claimed <= most) {
            return landed;
        }
        double share = most / claimed;
        return landed.scaled(share, share, share, 1);
    }

    /**
     * For a field that takes wickets away (see {@link FieldOdds}): the ones lost are all catches, so among those left
     * the other ways of getting out are more common. Catches never fall below {@link #LEAST_CAUGHT_ROLLS}, so beyond
     * that the others become rarer too.
     *
     * @param wickets multiplies how many wickets fall; 1 or more leaves the mix as it is
     * @return the mix among the wickets that are left
     */
    DismissalMix withFewerCatches(double wickets) {
        // Left alone otherwise, so that no rounding can change which dismissal a seeded roll gives
        if (wickets >= 1) {
            return this;
        }
        double others = bowled + lbw + stumped + runOut;
        double share = Math.min(1 / wickets, Math.max(1, (COMMON_ROLLS - LEAST_CAUGHT_ROLLS) / others));
        return scaled(share, share, share, share);
    }

    /**
     * @return this mix with each way of getting out but caught scaled by the shift, then scaled back together if that
     * would leave fewer than {@link #LEAST_CAUGHT_ROLLS} for catches
     */
    DismissalMix shifted(Shift shift) {
        DismissalMix moved = scaled(shift.bowled(), shift.lbw(), shift.stumped(), shift.runOut());
        double claimed = moved.bowled + moved.lbw + moved.stumped + moved.runOut;
        double most = COMMON_ROLLS - LEAST_CAUGHT_ROLLS;
        if (claimed <= most) {
            return moved;
        }
        double share = most / claimed;
        return moved.scaled(share, share, share, share);
    }

    /** Whatever the other dismissals leave. */
    double caught() {
        return COMMON_ROLLS - bowled - lbw - stumped - runOut;
    }

    /**
     * The dismissal for a roll out of the {@link #COMMON_ROLLS}, laid out in the same order as before the mix
     * depended on context: bowled, LBW, caught, stumped, run out. The bounds are fractional on
     * purpose, so the weights can scale smoothly: a whole-number roll rounds each share to whole rolls, but over many
     * wickets each dismissal still comes up about as often as its weight.
     */
    WicketType pick(int roll) {
        double bound = bowled;
        if (roll < bound) return WicketType.BOWLED;
        bound += lbw;
        if (roll < bound) return WicketType.LBW;
        bound += caught();
        if (roll < bound) return WicketType.CAUGHT;
        bound += stumped;
        if (roll < bound) return WicketType.STUMPED;
        // Run out can take every roll left only because caught() is worked out from the same total, so the run-out
        // share ends exactly at COMMON_ROLLS.
        return WicketType.RUN_OUT;
    }

    private DismissalMix scaled(double bowledBy, double lbwBy, double stumpedBy, double runOutBy) {
        return new DismissalMix(bowled * bowledBy, lbw * lbwBy, stumped * stumpedBy, runOut * runOutBy);
    }

    /**
     * How a category's dismissals differ from the men's mix for the same ball (see {@link #shifted}): each
     * multiplies that way of getting out, and caught takes up the difference.
     */
    record Shift(double bowled, double lbw, double stumped, double runOut) {
        static final Shift NONE = new Shift(1, 1, 1, 1);
    }
}
