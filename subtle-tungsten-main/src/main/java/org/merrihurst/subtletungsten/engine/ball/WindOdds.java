package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;

/**
 * What the wind does to a ball hit in the air. One hit downwind carries further, so more of them clear the rope and
 * fewer are caught on it, and one hit into the wind is held up. It's worked out as metres of carry, which count as the
 * rope being that much nearer or further does ({@link GroundOdds}), but for the sixes and the catches: a four runs
 * along the ground, whichever way the wind blows.
 * <p>
 * The carry one way is lost the other, so over every wind the sixes and catches come out as they would in a calm, and
 * a calm changes nothing at all. Nothing here draws a number.
 */
public final class WindOdds {

    /**
     * How many metres further a lofted shot carries for each mile an hour behind it. A fresh breeze straight behind a
     * hit is worth about five metres.
     */
    static final double CARRY_M_PER_MPH = 0.35;

    /**
     * How much the 4s and 6s together grow for each metre of carry. The sixes are a quarter or so of a T20's
     * boundaries, so this is about what more of them adds, leaving the 4s nearly as they were.
     */
    static final double BOUNDARIES_PER_METRE = 0.01;

    /** The most carry counted, either way, beyond which every six or every catch in the deep would go. */
    static final double MOST_CARRY_M = 12;

    /** The wind above which a high ball starts to move about on the fielder under it. */
    static final double SWIRLING_MPH = 10;

    /** How many more high catches go down for each mile an hour above {@link #SWIRLING_MPH}, as a share. */
    static final double DROPPED_PER_MPH = 0.015;

    /** How many more shots an attacking batter hits a way for each mile an hour the wind blows it, as a share. */
    static final double AIMED_PER_MPH = 0.015;

    /** How keen on the wind a batter playing normally is in a T20 and a 50-over match, where an attacking one is 1. */
    static final double KEEN_IN_T20 = 0.6;
    static final double KEEN_IN_ONE_DAY = 0.3;

    /** The weights of a shot's zones are whole numbers, so they're counted in this many parts to shift them a little. */
    private static final int PARTS = 100;

    private static final Zone[] ZONES = Zone.values();

    private WindOdds() {
    }

    /**
     * @param angle  degrees from straight past the bowler, positive to the batter's off side
     * @param ground the ground, turned to the end the ball is bowled towards
     * @return how many metres further than in a calm a ball hit in the air that way carries, negative if it's held up
     */
    public static double carryM(Wind wind, GroundEffect ground, double angle, BattingHand hand) {
        if (wind.calm()) {
            return 0;
        }
        return Math.clamp(CARRY_M_PER_MPH * wind.along(ground.bearing(angle, hand)), -MOST_CARRY_M, MOST_CARRY_M);
    }

    private static double carryM(Wind wind, GroundEffect ground, Zone zone, BattingHand hand) {
        return carryM(wind, ground, middle(zone), hand);
    }

    private static double middle(Zone zone) {
        return (zone.from() + zone.to()) / 2.0;
    }

    /**
     * @param rope the odds the rope's distance gives this ball
     * @return them with the wind's, which are the rope's themselves in a calm
     */
    static GroundOdds on(GroundOdds rope, Delivery delivery, int[] usualShots, int[] usualSixes) {
        Wind wind = delivery.weather().wind();
        if (wind.calm()) {
            return rope;
        }
        GroundEffect ground = delivery.ground();
        BattingHand hand = delivery.batter().battingAttributes().hand();
        if (delivery.towards() != null) {
            double carry = carryM(wind, ground, delivery.towards(), hand);
            return on(rope, carry, carry);
        }
        return on(rope, averageCarryM(wind, ground, usualShots, hand), averageCarryM(wind, ground, usualSixes, hand));
    }

    /**
     * @param shots how far the shots that may be caught are carried, in metres
     * @param sixes how far those that may go for six are
     */
    static GroundOdds on(GroundOdds rope, double shots, double sixes) {
        double boundaries = 1 + BOUNDARIES_PER_METRE * sixes;
        return new GroundOdds(rope.boundaryFactor() * boundaries,
                rope.sixFactor() * (1 + GroundOdds.SIXES_PER_METRE * sixes) / boundaries,
                rope.deepCatchFactor() * deepCatchFactor(shots));
    }

    private static double deepCatchFactor(double carryM) {
        return 1 - GroundOdds.DEEP_CATCHES_PER_METRE * carryM;
    }

    /**
     * @return how many times as many catches as in a calm a fielder in the deep in the zone takes, for whoever shares
     * the catches out among the fielders, as {@link GroundEffect#deepCatchFactor} is for the rope
     */
    public static double deepCatchFactor(Wind wind, GroundEffect ground, Zone zone, BattingHand hand) {
        return wind.calm() ? 1 : deepCatchFactor(carryM(wind, ground, zone, hand));
    }

    private static double averageCarryM(Wind wind, GroundEffect ground, int[] weights, BattingHand hand) {
        double total = 0;
        double sum = 0;
        for (Zone zone : ZONES) {
            int weight = weights[zone.ordinal()];
            total += weight;
            sum += weight * carryM(wind, ground, zone, hand);
        }
        return sum / total;
    }

    /**
     * @return how many times as often as in a calm a high catch is dropped
     */
    public static double dropped(Wind wind) {
        return 1 + DROPPED_PER_MPH * Math.max(0, wind.mph() - SWIRLING_MPH);
    }

    /**
     * A batter hitting in the air looks to go with the wind. One attacking does so most, one playing normally only where
     * they'd be hitting in the air anyway, and one defending not at all.
     *
     * @param weights how often the batter would aim at each zone in a calm, in the order of {@link Zone}'s constants
     * @return the weights they aim by, which are the very same ones when the wind makes no difference to them
     */
    public static int[] aimed(int[] weights, Delivery delivery) {
        Wind wind = delivery.weather().wind();
        double keen = wind.calm() ? 0 : keenness(delivery.aggression(), delivery.matchType());
        if (keen == 0) {
            return weights;
        }
        BattingHand hand = delivery.batter().battingAttributes().hand();
        int[] aimed = new int[weights.length];
        for (Zone zone : ZONES) {
            double along = wind.along(delivery.ground().bearing(middle(zone), hand));
            aimed[zone.ordinal()] = (int) Math.round(weights[zone.ordinal()] * PARTS
                    * Math.clamp(1 + keen * AIMED_PER_MPH * along, 0.5, 1.5));
        }
        return aimed;
    }

    private static double keenness(BattingAggression aggression, MatchType type) {
        return switch (aggression) {
            case ATTACK -> 1;
            case DEFEND -> 0;
            case NEUTRAL -> switch (type.tempo()) {
                case TWENTY20 -> KEEN_IN_T20;
                case ONE_DAY -> KEEN_IN_ONE_DAY;
                case LONG -> 0;
            };
        };
    }
}
