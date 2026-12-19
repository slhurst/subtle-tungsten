package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

/**
 * What where a ball landed does to its odds. It only reads the {@link Trajectory}, so it doesn't matter what worked the
 * trajectory out.
 * <p>
 * The values for lengths and lines are set so that they about cancel out over the spread an average bowler really has
 * (see {@code Delivering}). They're calibrated so that the batch simulator's detailed mode on a balanced pitch gets
 * about the results of its neutral one; check any change with {@code CalibrationReport}.
 *
 * @param surface        how the pitch plays for this ball, in place of the pitch as a whole
 * @param survivalEdge   added to the batter's survival edge, in rating points
 * @param scoringEdge    added to the batter's scoring edge, in rating points
 * @param boundaryFactor multiplies the share of scoring shots that go for 4 or 6
 * @param wide           whether it's a wide: drawn when nothing landed, otherwise called by where it passed the batter
 * @param bowledFactor   multiplies the bowled share of the dismissal mix
 * @param lbwFactor      multiplies the LBW share
 * @param stumpedFactor  multiplies the stumped share
 * @param noBall         whether the umpire has called it a no-ball for being a bouncer beyond the format's allowance
 *                       for the over (see {@link Bouncer})
 */
record LandingEffect(PitchAttributes surface, double survivalEdge, double scoringEdge, double boundaryFactor,
                     ExtraOdds.Wide wide, double bowledFactor, double lbwFactor, double stumpedFactor,
                     boolean noBall) {

    /**
     * What one thing about a landing is worth.
     *
     * @param survival   added to the survival edge
     * @param scoring    added to the scoring edge
     * @param boundaries multiplies the boundary share
     * @param stumps     multiplies the chances of being bowled and LBW
     */
    private record Worth(double survival, double scoring, double boundaries, double stumps) {
        static final Worth NOTHING = new Worth(0, 0, 1, 1);
    }

    /**
     * How far a seamer's ball usually moves off the pitch, in centimetres. Only movement beyond or short of this counts,
     * as the surface's help to the bowler is already in their rating.
     */
    static final double TYPICAL_SEAM_DEVIATION_CM = 4;

    /** Like {@link #TYPICAL_SEAM_DEVIATION_CM}, for a spinner, who turns it much further. */
    static final double TYPICAL_SPIN_DEVIATION_CM = 12;

    /** What a ball moving twice as far as usual adds to the batter's survival edge; a straight one takes it away. */
    static final double SURVIVAL_PER_DEVIATION = -3;

    /** The share of bowleds and LBWs that a ball moving twice as far as usual turns into catches off the edge. */
    static final double EDGED_PER_DEVIATION = 0.15;

    /** How many more stumpings a spinner gets for turning it twice as far as usual. */
    static final double STUMPED_PER_DEVIATION = 0.25;

    /**
     * How many points more spin than the pitch as a whole the surface must have for a spinner to get the full effect of
     * the rough.
     */
    static final double FULL_ROUGH_SPIN_POINTS = 40;

    /** A batter with less short-ball ability than this can't cope with a bouncer at pace (see {@link #bouncerFear}). */
    static final int BOUNCER_FEAR_BELOW = 50;

    /**
     * What each point of short-ball ability below {@link #BOUNCER_FEAR_BELOW} takes off a batter's edges against a
     * bouncer at full pace: a tail-ender of 20 is 15 rating points worse off against it, as it rears at the body.
     */
    static final double BOUNCER_FEAR_PER_POINT = 0.5;

    /** How many more stumpings a spinner gets out of the full rough. */
    static final double ROUGH_STUMPED = 1;

    /** The share of a spinner's bowleds and LBWs that the full rough turns into catches, mostly bat-pad. */
    static final double ROUGH_BAT_PAD = 0.25;

    /**
     * How much less often a ball that goes across the batter, from their leg side, traps them LBW than one that comes
     * in at them from their off side, as one pitching in line goes on past off stump more often and one pitching
     * outside off never comes back far enough.
     */
    static final double ACROSS_LBW = 0.75;

    /**
     * From wide of the crease, how much more often one that comes in traps the batter: there's more angle to bring the
     * ball that pitches outside off back into line.
     */
    static final double WIDE_IN_LBW = 1.15;

    /** Like {@link #ACROSS_LBW}, from wide of the crease, where the ball goes further across. */
    static final double WIDE_ACROSS_LBW = 0.6;

    /**
     * The effect of this delivery's landing. A {@link Landing#NEUTRAL} one leaves everything exactly as it was: the
     * pitch as a whole, nothing added to the edges and every factor 1.
     */
    static LandingEffect of(Delivery delivery) {
        return switch (delivery.landing()) {
            case Landing.Neutral _ -> new LandingEffect(delivery.pitch(), 0, 0, 1, ExtraOdds.Wide.DRAWN, 1, 1, 1,
                    false);
            case Landing.Pitched pitched -> of(pitched, delivery.pitch(), delivery.bowler().bowlingAttributes(),
                    delivery.batter().battingAttributes(), delivery.category(), WideLines.of(delivery.matchType()),
                    delivery.bouncersBowled() >= delivery.matchType().getBouncersPerOver());
        };
    }

    private static LandingEffect of(Landing.Pitched pitched, PitchAttributes whole, BowlingAttributes bowling,
                                    BattingAttributes batting, Category category, WideLines wideLines,
                                    boolean bouncersUsedUp) {
        BattingHand hand = batting.hand();
        Trajectory trajectory = pitched.trajectory();
        boolean bouncer = Bouncer.is(trajectory, bowling);
        Length length = Length.of(trajectory.landed(), bowling.speedInMph());
        Line line = Line.of(trajectory.landed(), hand);
        // A full toss never touches the pitch, so nothing the pitch does can count
        boolean bounced = length != Length.FULL_TOSS;
        boolean spin = bowling.style().isSpin();

        Worth byLength = switch (length) {
            case FULL_TOSS -> new Worth(10, 25, 1.6, 1);
            case YORKER -> new Worth(-8, -20, 0.6, 1.8);
            case FULL -> new Worth(-3, 10, 1.2, 1.2);
            case GOOD -> new Worth(-0.5, -1.5, 0.98, 1);
            case BACK_OF_LENGTH -> new Worth(10, 4, 0.98, 0.7);
            case SHORT -> new Worth(8, 12, 1.3, 0.2);
        };
        Worth byLine = switch (line) {
            case WIDE_DOWN_LEG -> new Worth(20, 10, 1.2, 0.5);
            case LEG -> new Worth(4, 12, 1.15, 0.8);
            case STUMPS -> new Worth(-5, 6, 1, 1.4);
            case OFF_CHANNEL -> new Worth(-0.5, -1.5, 0.99, 1);
            case WIDE_OUTSIDE_OFF -> new Worth(12, 8, 1.14, 0.5);
        };
        // A bouncer called a no-ball is still feared, as the batter has to face it all the same
        double fear = bouncer ? bouncerFear(batting, bowling, category) : 0;
        Worth byBounce = !bounced ? Worth.NOTHING : switch (trajectory.bounce()) {
            case KEPT_LOW -> new Worth(-8, 0, 0.8, 1.8);
            case TRUE -> Worth.NOTHING;
            case STEEP -> new Worth(-5, -5, 1, 0.3);
        };
        // Judged where the ball reaches the batter, so after it has moved off the pitch, if it bounced at all. Nothing
        // more is drawn: the bowler's accuracy has already decided how far the line strays, so it counts only once
        PitchSpot passing = bounced ? trajectory.landed().plus(0, trajectory.deviationCm()) : trajectory.landed();
        ExtraOdds.Wide wide = wideLines.isWide(passing, hand) ? ExtraOdds.Wide.CALLED : ExtraOdds.Wide.NOT_CALLED;

        double typical = spin ? TYPICAL_SPIN_DEVIATION_CM : TYPICAL_SEAM_DEVIATION_CM;
        double deviation = bounced ? Math.clamp(Math.abs(trajectory.deviationCm()) / typical - 1, -1, 2) : 0;
        double rough = spin && bounced
                ? Math.clamp((pitched.surface().spin() - whole.spin()) / FULL_ROUGH_SPIN_POINTS, 0, 1) : 0;

        double stumps = byLength.stumps() * byLine.stumps() * byBounce.stumps()
                * (1 - EDGED_PER_DEVIATION * deviation) * (1 - ROUGH_BAT_PAD * rough);
        // Nobody is LBW to a ball that pitched outside leg stump, though a full toss doesn't pitch at all
        boolean pitchedOutsideLeg = bounced && (line == Line.LEG || line == Line.WIDE_DOWN_LEG);
        double stumped = spin ? (1 + STUMPED_PER_DEVIATION * Math.max(0, deviation)) * (1 + ROUGH_STUMPED * rough) : 1;

        return new LandingEffect(pitched.surface(),
                byLength.survival() + byLine.survival() + byBounce.survival() + SURVIVAL_PER_DEVIATION * deviation
                        - fear,
                byLength.scoring() + byLine.scoring() + byBounce.scoring() - fear,
                byLength.boundaries() * byLine.boundaries() * byBounce.boundaries(),
                wide, stumps, pitchedOutsideLeg ? 0 : stumps * lbwByAngle(trajectory.angle(), bowling.arm(), hand),
                stumped, bouncersUsedUp && bouncer);
    }

    /**
     * Coming in from close to the stumps is how most balls are bowled, so it's the one that changes nothing.
     *
     * @return what the angle the ball came in at multiplies the LBW share by
     */
    static double lbwByAngle(Angle angle, BowlingArm arm, BattingHand hand) {
        boolean comesIn = angle.comesIn(arm, hand);
        if (angle.wide()) {
            return comesIn ? WIDE_IN_LBW : WIDE_ACROSS_LBW;
        }
        return comesIn ? 1 : ACROSS_LBW;
    }

    /**
     * What a bouncer takes off the survival and scoring edges of a batter without the technique for it:
     * {@link #BOUNCER_FEAR_PER_POINT} for each point of short-ball ability below {@link #BOUNCER_FEAR_BELOW}, as much
     * of it as the bowler's pace makes the short ball a threat. It goes by the ability itself rather than its gap from
     * the overall rating, as the gap already counts on every ball the bowler bowls, and a tail-ender whose abilities
     * are all alike is still out of their depth against a bouncer. It's why a quick bowler bounces the tail.
     */
    static double bouncerFear(BattingAttributes batting, BowlingAttributes bowling, Category category) {
        return Math.max(0, BOUNCER_FEAR_BELOW - batting.shortBallAbility()) * BOUNCER_FEAR_PER_POINT
                * AttributeBasedBallCalculator.shortBallThreat(bowling, category);
    }

    /**
     * @return the dismissal mix for a ball with this landing, given the mix for its {@link #surface}
     */
    DismissalMix applyTo(DismissalMix mix) {
        return mix.landed(bowledFactor, lbwFactor, stumpedFactor);
    }
}
