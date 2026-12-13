package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.Arrays;

/**
 * How a {@link FieldEffect} scales the odds. The constants say what fielders are worth, each as a share of the usual
 * chance, and only the difference from the standard field counts. Both fields are judged against where this ball's shots
 * are likely to go, so a field has to suit the line and length being bowled to be worth anything.
 * <p>
 * When the ball has a {@linkplain Delivery#towards() direction}, the ring and deep fielders are judged on that zone
 * alone, as they're the ones the shot goes to, while the close catchers still wait for edges from anywhere. The
 * standard field is still judged on every zone, so that averaged over where the shots go, the odds come out as they
 * would without a direction: what a fielder in a zone is worth is linear in its share of the shots.
 */
final class FieldOdds {

    /**
     * What each further fielder of the same depth in a zone leaves uncovered, as they get in each other's way: one
     * covers 60% of it and two 84%.
     */
    private static final double LEFT_BY_EACH_FIELDER = 0.4;

    /** The share of scoring shots into a covered zone that a ring fielder stops. */
    private static final double RING_SAVES_RUNS = 0.25;

    /** The extra scoring shots into a covered zone whose fielder is back, giving away the single. */
    private static final double DEEP_GIVES_SINGLES = 0.1;

    /** The share of boundaries through a covered zone that a deep fielder saves. */
    private static final double DEEP_SAVES_BOUNDARIES = 0.6;

    /** The share of boundaries through a covered zone that a ring fielder cuts off. */
    private static final double RING_SAVES_BOUNDARIES = 0.1;

    /**
     * The extra wickets from the first close catcher in a zone, when it gets its usual share of the shots. Set so that
     * the computer's fields take wickets in the simulator's detailed mode about as fast as standard ones do, as its
     * captain attacks more often than it defends.
     */
    private static final double CLOSE_CATCHES = 0.03;

    /** What each further close catcher in a zone is worth, as a share of the one before. */
    private static final double NEXT_CLOSE_CATCHER = 0.7;

    /** The extra wickets from ring fielders covering every shot, who catch the mistimed ones. */
    private static final double RING_CATCHES = 0.15;

    /** The extra wickets from deep fielders covering every shot, who catch the ones hit in the air. */
    private static final double DEEP_CATCHES = 0.08;

    /** The zone weights of a ball that wasn't landed, whatever the batter's hand and the bowler's speed. */
    private static final int[] USUAL = ShotZones.shots(null, null, 0);

    private FieldOdds() {
    }

    /**
     * @return how the delivery's field scales its odds, judged against where shots off its landing go, or against the
     * usual spread of shots if it wasn't landed. The phase's own effect ({@link BallOdds#inPhase}) is included
     */
    static BallOdds.Approach of(Delivery delivery) {
        BowlingAttributes bowling = delivery.bowler().bowlingAttributes();
        // Most balls are to the standard field, which doesn't care where they go
        if (delivery.field() instanceof FieldEffect.Standard) {
            return BallOdds.inPhase(delivery.phase());
        }
        return of(delivery.field(), delivery.phase(), bowling.style(), weights(delivery), delivery.towards());
    }

    private static int[] weights(Delivery delivery) {
        return switch (delivery.landing()) {
            case Landing.Neutral _ -> USUAL;
            case Landing.Pitched pitched -> ShotZones.shots(pitched.trajectory(),
                    delivery.batter().battingAttributes().hand(), delivery.bowler().bowlingAttributes().speedInMph());
        };
    }

    /**
     * @return the share of the catches off this ball that would be taken in the deep, as {@code Fielding} shares them
     * out (see {@link CatchingWeights}): none unless a deep fielder stands where the shot goes, judged by its landing
     * and aim. With no field set, the standard field's fielders count
     */
    static double caughtInTheDeep(Delivery delivery) {
        return caughtInTheDeep(fieldOf(delivery), weights(delivery), delivery.towards());
    }

    /**
     * Like {@link #caughtInTheDeep(Delivery)}, against the usual spread of shots, for a calculator that ignores the
     * landing and the aim.
     */
    static double caughtInTheDeepUsually(Delivery delivery) {
        return caughtInTheDeep(fieldOf(delivery), USUAL, null);
    }

    private static Field fieldOf(Delivery delivery) {
        return switch (delivery.field()) {
            case FieldEffect.Placed(Field field) -> field;
            case FieldEffect.Standard _ -> FieldPreset.STANDARD.field(delivery.phase(),
                    delivery.bowler().bowlingAttributes().style());
        };
    }

    private static double caughtInTheDeep(Field field, int[] weights, Zone towards) {
        return CatchingWeights.inTheDeep(field, weights, towards);
    }

    /**
     * Like {@link #of(Delivery)}, for a ball that wasn't landed.
     */
    static BallOdds.Approach of(FieldEffect effect, InningsPhase phase, BowlingStyle style) {
        return of(effect, phase, style, USUAL, null);
    }

    /**
     * How the delivery's field scales the odds compared with the standard field for its phase and bowler, without the
     * phase's own effect, for a calculator that ignores phases. Such a calculator ignores the landing and the aim too,
     * so the field is judged against the usual spread of shots.
     *
     * @return {@link BallOdds.Approach#NEUTRAL} for the standard field
     */
    static BallOdds.Approach relative(Delivery delivery) {
        return relative(delivery.field(), delivery.phase(), delivery.bowler().bowlingAttributes().style(), USUAL,
                null);
    }

    private static BallOdds.Approach of(FieldEffect effect, InningsPhase phase, BowlingStyle style, int[] weights,
                                        Zone towards) {
        BallOdds.Approach inPhase = BallOdds.inPhase(phase);
        if (effect instanceof FieldEffect.Standard) {
            return inPhase;
        }
        BallOdds.Approach relative = relative(effect, phase, style, weights, towards);
        return new BallOdds.Approach(inPhase.wicketFactor() * relative.wicketFactor(),
                inPhase.scoringFactor() * relative.scoringFactor(),
                inPhase.boundaryFactor() * relative.boundaryFactor());
    }

    private static BallOdds.Approach relative(FieldEffect effect, InningsPhase phase, BowlingStyle style,
                                              int[] weights, Zone towards) {
        return switch (effect) {
            case FieldEffect.Standard _ -> BallOdds.Approach.NEUTRAL;
            case FieldEffect.Placed(Field field) -> {
                BallOdds.Approach set = raw(field, weights, towards);
                BallOdds.Approach standard = raw(FieldPreset.STANDARD.field(phase, style), weights, null);
                // Without a direction, each ratio is exactly 1 for the standard field, which leaves the odds it
                // scales untouched. With one, it's 1 on average over where the shots go
                yield new BallOdds.Approach(set.wicketFactor() / standard.wicketFactor(),
                        set.scoringFactor() / standard.scoringFactor(),
                        set.boundaryFactor() / standard.boundaryFactor());
            }
        };
    }

    /**
     * What a field is worth on its own, which only means something compared with another's.
     *
     * @param weights how often shots go to each zone, as {@link ShotZones#shots} gives them
     * @param towards the zone this shot goes to, or {@code null} to judge the ring and deep fielders on every zone, by
     *                its share of the shots
     */
    private static BallOdds.Approach raw(Field field, int[] weights, Zone towards) {
        double total = Arrays.stream(weights).sum();
        double usualTotal = Arrays.stream(USUAL).sum();
        double wickets = 1;
        double scoring = 1;
        double boundaries = 1;
        for (Zone zone : Zone.values()) {
            double share = weights[zone.ordinal()] / total;
            double aimed = towards == null ? share : zone == towards ? 1 : 0;
            double ring = covered(count(field, zone, Depth.RING));
            double deep = covered(count(field, zone, Depth.DEEP));
            // Close catchers wait for edges, which are far commoner than their zones' share of shots would suggest, so
            // they're only weighted by how much busier than usual the zone is
            double busy = share / (USUAL[zone.ordinal()] / usualTotal);
            double catchers = (1 - Math.pow(NEXT_CLOSE_CATCHER, count(field, zone, Depth.CLOSE)))
                    / (1 - NEXT_CLOSE_CATCHER);
            wickets += CLOSE_CATCHES * busy * catchers + aimed * (RING_CATCHES * ring + DEEP_CATCHES * deep);
            scoring += aimed * (DEEP_GIVES_SINGLES * deep - RING_SAVES_RUNS * ring);
            boundaries -= aimed * (DEEP_SAVES_BOUNDARIES * deep + RING_SAVES_BOUNDARIES * ring);
        }
        return new BallOdds.Approach(wickets, scoring, boundaries);
    }

    private static int count(Field field, Zone zone, Depth depth) {
        return field.count(position -> position.zone() == zone && position.depth() == depth);
    }

    private static double covered(int fielders) {
        return 1 - Math.pow(LEFT_BY_EACH_FIELDER, fielders);
    }
}
