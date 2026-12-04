package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

/**
 * The chances of each common way of getting out, in percent, given who's bowling, how the batter is playing and how
 * the pitch is behaving. They share the 99 rolls out of 100 that aren't a rare dismissal, and caught takes whatever
 * the others leave. Averaged over a typical Test, with seam bowling most of the overs, they come out close to the real
 * mix: about 59% caught, 18% bowled, 17% LBW, 3% run out and 2% stumped.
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
     * How much more often the ball beats the bat and hits the stumps or pads per point of
     * {@link PitchAttributes#unevenBounce()} above a midway pitch's, or less often per point below. That's 15% per 25
     * points, so a {@link PitchAttributes#WORN} pitch gives 15% more bowleds and LBWs than a midway one, and a
     * {@link PitchAttributes#FRESH} one 15% fewer.
     */
    static final double BEATEN_PER_BOUNCE_POINT = 0.006;

    static DismissalMix of(BowlingStyle style, BattingAggression aggression, PitchAttributes pitch) {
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
        // An attacking batter plays more shots, so more get caught or leave the crease and get stumped, and fewer
        // balls are left to hit the stumps or pads. A defending one is the opposite.
        mix = switch (aggression) {
            case ATTACK -> mix.scaled(0.85, 0.75, 1.5);
            case NEUTRAL -> mix;
            case DEFEND -> mix.scaled(1.2, 1.3, 0.5);
        };
        double beaten = 1 + (pitch.unevenBounce() - PitchAttributes.MIDWAY.unevenBounce()) * BEATEN_PER_BOUNCE_POINT;
        return mix.scaled(beaten, beaten, 1);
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

    private DismissalMix scaled(double bowledBy, double lbwBy, double stumpedBy) {
        return new DismissalMix(bowled * bowledBy, lbw * lbwBy, stumped * stumpedBy, runOut);
    }
}
