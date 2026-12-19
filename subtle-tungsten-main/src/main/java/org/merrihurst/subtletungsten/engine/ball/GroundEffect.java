package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.Objects;

/**
 * The ground a ball is played at, so far as it changes the odds: where its rope is, and which way round the ball is
 * bowled on it. This is what a {@link Delivery} and {@code OverCalculator.Conditions} carry, and {@link GroundOdds}
 * says what it does. {@link #NEUTRAL}, the reference ground's round rope, changes nothing, so a match played there
 * draws and scores as every match did before grounds counted.
 *
 * @param boundary where the rope is, by the bearings of {@code docs/3d-moments.md}, with 0 straight beyond end A
 * @param towards  the end the ball is bowled towards, so that a shot to the leg side is hit towards one side of the
 *                 ground or the other. It makes no difference on a round ground
 * @param referenceM the distance the rope is judged against, at which it changes nothing: {@link Boundary#REFERENCE_M}
 *                   in a men's match and {@link Boundary#WOMEN_REFERENCE_M} in a women's, whose odds are tuned to
 *                   their own game's grounds
 */
public record GroundEffect(Boundary boundary, End towards, double referenceM) {

    /** A round rope {@link Boundary#REFERENCE_M} away, as every match had before grounds differed. */
    public static final GroundEffect NEUTRAL = new GroundEffect(Boundary.REFERENCE);

    public GroundEffect {
        Objects.requireNonNull(boundary, "boundary");
        Objects.requireNonNull(towards, "towards");
    }

    /**
     * A ground judged as a men's match's is.
     */
    public GroundEffect(Boundary boundary, End towards) {
        this(boundary, towards, Boundary.REFERENCE_M);
    }

    /**
     * A ground with the ball bowled towards end A, as the first over of an innings is.
     */
    public GroundEffect(Boundary boundary) {
        this(boundary, End.A);
    }

    /**
     * @return the reference ground of the category: {@link #NEUTRAL} for men, and a round rope
     * {@link Boundary#WOMEN_REFERENCE_M} away for women
     */
    public static GroundEffect neutral(Category category) {
        return switch (category) {
            case MEN -> NEUTRAL;
            case WOMEN -> new GroundEffect(Boundary.REFERENCE.forWomen()).judgedAs(Category.WOMEN);
        };
    }

    /**
     * @return this rope, judged against the category's reference. A men's ground is this one, unchanged. The rope
     * itself doesn't move: a women's match's is brought in when the match is made (see
     * {@link MatchGround#forWomen})
     */
    public GroundEffect judgedAs(Category category) {
        double reference = switch (category) {
            case MEN -> Boundary.REFERENCE_M;
            case WOMEN -> Boundary.WOMEN_REFERENCE_M;
        };
        if (reference == referenceM) {
            return this;
        }
        return new GroundEffect(boundary, towards, reference);
    }

    public static GroundEffect of(MatchGround ground) {
        return new GroundEffect(ground.boundary());
    }

    /**
     * @return this ground, with the ball bowled towards {@code end}
     */
    public GroundEffect bowledTowards(End end) {
        return end == towards ? this : new GroundEffect(boundary, end, referenceM);
    }

    /**
     * @param angle degrees from straight past the bowler, positive to the batter's off side, as {@link Zone}s are
     * @param hand  the batter's hand, or {@code null} for a right-hander's
     * @return the ground's bearing in that direction. Bowled towards A, the striker is at A's end, so a straight hit
     * goes beyond B, at bearing 180, and a right-hander's off side is towards bearing 90
     */
    public double bearing(double angle, BattingHand hand) {
        double offSide = hand == BattingHand.LEFT ? -angle : angle;
        return towards == End.A ? 180 - offSide : -offSide;
    }

    /**
     * @return how far the rope is in the middle of {@code zone}, in metres, for a batter of that hand
     */
    public double distanceM(Zone zone, BattingHand hand) {
        if (boundary.circular()) {
            return boundary.meanM();
        }
        return boundary.distanceTowards(bearing((zone.from() + zone.to()) / 2.0, hand));
    }

    /**
     * @param weights how often shots go to each zone, in the order of {@link Zone}'s constants
     * @return how far the rope is on average for those shots, in metres
     */
    double distanceM(int[] weights, BattingHand hand) {
        if (boundary.circular()) {
            return boundary.meanM();
        }
        double total = 0;
        double sum = 0;
        for (Zone zone : Zone.values()) {
            total += weights[zone.ordinal()];
            sum += weights[zone.ordinal()] * distanceM(zone, hand);
        }
        return sum / total;
    }

    /**
     * @return how many times as many catches as on the reference ground a fielder in the deep in {@code zone} takes
     * here (see {@link GroundOdds#deepCatchFactor()}), for whoever shares the catches out among the fielders
     */
    public double deepCatchFactor(Zone zone, BattingHand hand) {
        return GroundOdds.at(distanceM(zone, hand), referenceM).deepCatchFactor();
    }
}
