package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

/**
 * What where a ball landed does to its odds. It only reads the {@link Trajectory}, so it doesn't matter what worked the
 * trajectory out.
 * <p>
 * The values for lengths and lines are set so that they about cancel out over an average bowler's spread: a good length
 * (or line, in the off channel) 70% of the time, and 15% each of a fuller and a shorter one (or a straighter and a wider
 * one). Yorkers, full tosses, long hops and balls down the leg side are on top of that. They're calibrated so that the
 * batch simulator's detailed mode on a balanced pitch gets about the results of its neutral one; check any change with
 * {@code CalibrationReport}.
 *
 * @param surface        how the pitch plays for this ball, in place of the pitch as a whole
 * @param survivalEdge   added to the batter's survival edge, in rating points
 * @param scoringEdge    added to the batter's scoring edge, in rating points
 * @param boundaryFactor multiplies the share of scoring shots that go for 4 or 6
 * @param wideFactor     multiplies the chance of a wide
 * @param bowledFactor   multiplies the bowled share of the dismissal mix
 * @param lbwFactor      multiplies the LBW share
 * @param stumpedFactor  multiplies the stumped share
 */
record LandingEffect(PitchAttributes surface, double survivalEdge, double scoringEdge, double boundaryFactor,
                     double wideFactor, double bowledFactor, double lbwFactor, double stumpedFactor) {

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

    /** How many more stumpings a spinner gets out of the full rough. */
    static final double ROUGH_STUMPED = 1;

    /** The share of a spinner's bowleds and LBWs that the full rough turns into catches, mostly bat-pad. */
    static final double ROUGH_BAT_PAD = 0.25;

    /**
     * The effect of this delivery's landing. A {@link Landing#NEUTRAL} one leaves everything exactly as it was: the
     * pitch as a whole, nothing added to the edges and every factor 1.
     */
    static LandingEffect of(Delivery delivery) {
        return switch (delivery.landing()) {
            case Landing.Neutral _ -> new LandingEffect(delivery.pitch(), 0, 0, 1, 1, 1, 1, 1);
            case Landing.Pitched pitched -> of(pitched, delivery.pitch(), delivery.bowler().bowlingAttributes(),
                    delivery.batter().battingAttributes().hand());
        };
    }

    private static LandingEffect of(Landing.Pitched pitched, PitchAttributes whole, BowlingAttributes bowling,
                                    BattingHand hand) {
        Trajectory trajectory = pitched.trajectory();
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
        Worth byBounce = !bounced ? Worth.NOTHING : switch (trajectory.bounce()) {
            case KEPT_LOW -> new Worth(-8, 0, 0.8, 1.8);
            case TRUE -> Worth.NOTHING;
            case STEEP -> new Worth(-5, -5, 1, 0.3);
        };
        double wides = switch (line) {
            case WIDE_DOWN_LEG -> 10;
            case LEG -> 2;
            case STUMPS -> 0.35;
            case OFF_CHANNEL -> 0.65;
            case WIDE_OUTSIDE_OFF -> 5;
        };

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
                byLength.survival() + byLine.survival() + byBounce.survival() + SURVIVAL_PER_DEVIATION * deviation,
                byLength.scoring() + byLine.scoring() + byBounce.scoring(),
                byLength.boundaries() * byLine.boundaries() * byBounce.boundaries(),
                wides, stumps, pitchedOutsideLeg ? 0 : stumps, stumped);
    }

    /**
     * @return the dismissal mix for a ball with this landing, given the mix for its {@link #surface}
     */
    DismissalMix applyTo(DismissalMix mix) {
        return mix.landed(bowledFactor, lbwFactor, stumpedFactor);
    }
}
