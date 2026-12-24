package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.players.BattingHand;

/**
 * How far away the rope is changes three things about the odds, each as a share of what they are on the reference
 * ground ({@link Boundary#REFERENCE_M}): how many scoring shots reach the boundary, how many of those carry it for six,
 * and how many catches are taken in the deep. A short boundary means more 4s and many more 6s, as mishits that would
 * have been caught on the rope clear it, and a long one the reverse. Each moves evenly with the distance, which over the
 * grounds' sizes (60 to 76 metres) is as close to what's seen as anything more elaborate.
 *
 * @param boundaryFactor  multiplies the share of scoring shots that go for 4 or 6
 * @param sixFactor       multiplies the share of those that are 6s
 * @param deepCatchFactor multiplies the catches taken in the deep
 */
record GroundOdds(double boundaryFactor, double sixFactor, double deepCatchFactor) {

    /** The reference ground, which changes nothing. */
    static final GroundOdds NEUTRAL = new GroundOdds(1, 1, 1);

    /**
     * How much the 4s and 6s together grow for each metre the rope is closer than the reference ground's, or shrink
     * for each metre further. More shots reach a short boundary, and many that would have been 4s carry it for 6, so
     * that in a T20, where sixes are commonest, a short boundary gives about as many 4s as a long one, and in a Test
     * more.
     */
    static final double BOUNDARIES_PER_METRE = 0.02;

    /**
     * How much the weight of the 6s grows for each metre the rope is closer than the reference ground's, or shrinks for
     * each metre further. Some of it is lost as the boundaries' weight is shared out against the other runs (see
     * {@code RunOdds.boundaryWeighted}) and as fewer catches mean more batters getting out other ways, so in the
     * simulator it gives about a third more 6s at 62 metres than at 68, and a third fewer at 75.
     */
    static final double SIXES_PER_METRE = 0.055;

    /**
     * How much the deep fielders' weight for catches falls for each metre the rope is closer than the reference
     * ground's, or rises for each metre further. A catch that would have been taken on a long boundary is a six on a
     * short one. As the deep fielders take only some of the catches, their share moves by less than their weight, so in
     * the simulator it gives about a fifth fewer catches in the deep at 62 metres than at 68, and a fifth more at 75.
     */
    static final double DEEP_CATCHES_PER_METRE = 0.035;

    /**
     * The shortest and longest ropes the factors are worked out for. Beyond them the slopes would take away every 6 or
     * every catch in the deep, so a rope further off counts as this far. The grounds there are, from 55 metres for a
     * village green to 77 for the headquarters, stay well inside them.
     */
    static final double SHORTEST_M = 50;
    static final double LONGEST_M = 80;

    /**
     * @param distanceM how far away the rope is, in metres
     */
    static GroundOdds at(double distanceM) {
        return at(distanceM, Boundary.REFERENCE_M);
    }

    /**
     * @param referenceM the distance at which the rope changes nothing (see {@link GroundEffect#referenceM})
     */
    static GroundOdds at(double distanceM, double referenceM) {
        double shorter = referenceM - Math.clamp(distanceM, SHORTEST_M, LONGEST_M);
        // Exactly 1 for the reference ground, so its balls take the branches they did before grounds counted
        double boundaries = 1 + BOUNDARIES_PER_METRE * shorter;
        return new GroundOdds(boundaries, (1 + SIXES_PER_METRE * shorter) / boundaries,
                1 - DEEP_CATCHES_PER_METRE * shorter);
    }

    /**
     * @return what the rope does to this ball, and the wind to how far it carries towards it (see {@link WindOdds})
     */
    static GroundOdds of(Delivery delivery) {
        return WindOdds.on(ofRope(delivery), delivery, USUAL_SHOTS, USUAL_SIXES);
    }

    private static GroundOdds ofRope(Delivery delivery) {
        GroundEffect ground = delivery.ground();
        if (ground.boundary().circular()) {
            return at(ground.boundary().meanM(), ground.referenceM());
        }
        BattingHand hand = delivery.batter().battingAttributes().hand();
        if (delivery.towards() != null) {
            return at(ground.distanceM(delivery.towards(), hand), ground.referenceM());
        }
        // Not aimed: the 4s and the catches go where shots usually go, and the 6s where sixes usually go, which is
        // mostly in front of square, so a short square boundary gives more 4s than 6s
        GroundOdds shots = at(ground.distanceM(USUAL_SHOTS, hand), ground.referenceM());
        GroundOdds sixes = at(ground.distanceM(USUAL_SIXES, hand), ground.referenceM());
        return new GroundOdds(shots.boundaryFactor(),
                sixes.boundaryFactor() * sixes.sixFactor() / shots.boundaryFactor(), shots.deepCatchFactor());
    }

    private static final int[] USUAL_SHOTS = ShotZones.shots(null, null, 0);
    private static final int[] USUAL_SIXES = ShotZones.sixes(null, null, 0);

    /**
     * @return the factors on the runs off a ball, to scale an approach's by (see {@link Approach#withField})
     */
    Approach scoring() {
        return new Approach(1, 1, boundaryFactor, sixFactor);
    }

    /**
     * As {@link #wickets(double)}, for a calculator whose wickets are otherwise the usual mix for the ball, of which
     * the catches are the caught share and the deep fielders take their usual part of those.
     */
    double wickets(DismissalMix mix, Delivery delivery) {
        if (deepCatchFactor == 1) {
            return 1;
        }
        return wickets(mix.caught() / DismissalMix.COMMON_ROLLS * FieldOdds.caughtInTheDeepUsually(delivery));
    }

    /**
     * Only catches in the deep change: edges to the keeper and slips, close catches and caught-and-bowled are the same
     * at any ground. So the chance of a wicket moves by the deep catches' share of the wickets, and among those that
     * fall only the catches change, as they do for a field's wicket factor (see
     * {@link BallOdds#wicket(java.util.random.RandomGenerator, double, Approach, double)}).
     *
     * @param caughtInTheDeep the share of wickets that are catches in the deep, on the reference ground
     * @return what the ground multiplies the chance of a wicket by: exactly 1 on the reference ground, or where nobody
     * is out in the deep
     */
    double wickets(double caughtInTheDeep) {
        if (deepCatchFactor == 1 || caughtInTheDeep == 0) {
            return 1;
        }
        return 1 + caughtInTheDeep * (deepCatchFactor - 1);
    }
}
