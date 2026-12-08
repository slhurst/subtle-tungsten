package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.Arrays;

/**
 * How a {@link FieldEffect} scales the odds. The constants say what fielders are worth, each as a share of the usual
 * chance, and only the difference from the standard field counts.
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
    private static final double CLOSE_CATCHES = 0.05;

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
     * @return how this field scales the odds of a ball in this phase from a bowler of this style, the phase's own
     * effect ({@link BallOdds#inPhase}) included
     */
    static BallOdds.Approach of(FieldEffect effect, InningsPhase phase, BowlingStyle style) {
        BallOdds.Approach inPhase = BallOdds.inPhase(phase);
        return switch (effect) {
            case FieldEffect.Standard _ -> inPhase;
            case FieldEffect.Placed(Field field) -> {
                BallOdds.Approach set = raw(field, USUAL);
                BallOdds.Approach standard = raw(FieldPreset.STANDARD.field(phase, style), USUAL);
                // Each ratio is exactly 1 for the standard field, which leaves the phase's numbers untouched
                yield new BallOdds.Approach(inPhase.wicketFactor() * (set.wicketFactor() / standard.wicketFactor()),
                        inPhase.scoringFactor() * (set.scoringFactor() / standard.scoringFactor()),
                        inPhase.boundaryFactor() * (set.boundaryFactor() / standard.boundaryFactor()));
            }
        };
    }

    /**
     * What a field is worth on its own, which only means something compared with another's.
     *
     * @param weights how often shots go to each zone, as {@link ShotZones#shots} gives them. It's only ever the usual
     *                weights for now; it's a parameter so that the field can be judged against where a landed ball is
     *                likely to go
     */
    private static BallOdds.Approach raw(Field field, int[] weights) {
        double total = Arrays.stream(weights).sum();
        double usualTotal = Arrays.stream(USUAL).sum();
        double wickets = 1;
        double scoring = 1;
        double boundaries = 1;
        for (Zone zone : Zone.values()) {
            double share = weights[zone.ordinal()] / total;
            double ring = covered(count(field, zone, Depth.RING));
            double deep = covered(count(field, zone, Depth.DEEP));
            // Close catchers wait for edges, which are far commoner than their zones' share of shots would suggest, so
            // they're only weighted by how much busier than usual the zone is
            double busy = share / (USUAL[zone.ordinal()] / usualTotal);
            double catchers = (1 - Math.pow(NEXT_CLOSE_CATCHER, count(field, zone, Depth.CLOSE)))
                    / (1 - NEXT_CLOSE_CATCHER);
            wickets += CLOSE_CATCHES * busy * catchers + share * (RING_CATCHES * ring + DEEP_CATCHES * deep);
            scoring += share * (DEEP_GIVES_SINGLES * deep - RING_SAVES_RUNS * ring);
            boundaries -= share * (DEEP_SAVES_BOUNDARIES * deep + RING_SAVES_BOUNDARIES * ring);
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
