package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;

/**
 * The ground in words: how big it is, and where its short boundary is for the batter facing. Like
 * {@link WeatherCondition}, it lives beside {@link GroundOdds}, so what the user is told can't drift from what the
 * rope does.
 *
 * @param name   the ground's name
 * @param detail its size and shape, and what they do, in sentences
 */
public record GroundCondition(String name, String detail) {

    /**
     * How many metres from the reference ground's rope a ground's average has to be to be called small or big. At
     * that distance {@link GroundOdds} moves the sixes by about a sixth.
     */
    static final double SIZE_M = 3;

    /** How many metres shorter one square boundary has to be than the other to be called the short one. */
    static final double SHORT_SIDE_M = 2;

    /**
     * @param towards the end the next ball is bowled towards
     * @param hand    the hand of the batter facing it, which says which side of the ground is their leg side
     */
    public static GroundCondition of(MatchGround ground, End towards, BattingHand hand) {
        Boundary boundary = ground.boundary();
        double mean = boundary.meanM();
        String size;
        if (mean <= Boundary.REFERENCE_M - SIZE_M) {
            size = "A small ground: more sixes, and fewer catches in the deep.";
        } else if (mean >= Boundary.REFERENCE_M + SIZE_M) {
            size = "A big ground: fewer sixes, and more catches in the deep.";
        } else {
            size = "A ground of the usual size.";
        }
        if (boundary.circular()) {
            return new GroundCondition(ground.name(), size + " The rope is " + metres(mean) + " away all round.");
        }
        GroundEffect effect = new GroundEffect(boundary, towards);
        double straight = boundary.distanceTowards(effect.bearing(0, hand));
        double offSide = boundary.distanceTowards(effect.bearing(90, hand));
        double legSide = boundary.distanceTowards(effect.bearing(-90, hand));
        if (Math.abs(offSide - legSide) < SHORT_SIDE_M) {
            return new GroundCondition(ground.name(), size + " The rope is " + metres(straight) + " straight and "
                    + metres((offSide + legSide) / 2) + " square.");
        }
        String shape = " The rope is " + metres(straight) + " straight and " + metres(Math.max(offSide, legSide))
                + " square, with a short boundary of " + metres(Math.min(offSide, legSide)) + " on the "
                + (hand == BattingHand.LEFT ? "left-hander's " : "right-hander's ") + (legSide < offSide ? "leg" : "off")
                + " side from this end";
        return new GroundCondition(ground.name(), size + shape + ".");
    }

    /**
     * @return the rope's distances straight and square, for a page about the ground rather than a ball, e.g.
     * {@code "72 m straight, and 61 and 67 m square"}
     */
    public static String dimensions(Boundary boundary) {
        if (boundary.circular()) {
            return metres(boundary.meanM()) + " all round";
        }
        // Bearing 0 is straight beyond end A, and 90 and 270 square either side
        double straight = boundary.distanceTowards(0);
        double one = boundary.distanceTowards(90);
        double other = boundary.distanceTowards(270);
        if (Math.abs(one - other) < SHORT_SIDE_M) {
            return metres(straight) + " straight and " + metres((one + other) / 2) + " square";
        }
        return metres(straight) + " straight, and " + Math.round(Math.min(one, other)) + " and "
                + metres(Math.max(one, other)) + " square";
    }

    private static String metres(double m) {
        return Math.round(m) + " m";
    }
}
