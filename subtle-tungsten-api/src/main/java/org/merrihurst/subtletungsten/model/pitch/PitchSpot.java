package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.players.BattingHand;

/**
 * A place on the pitch, in physical units so that a later physical model of the ball's flight can use it as it is.
 * <p>
 * The line is measured as a bowler sees it when bowling towards the end the spot is at, rather than from the batter,
 * so a spot stays in the same place whoever is batting: the rough a bowler's follow-through makes is in the same spot
 * for a right-hander as for a left-hander, but outside the off stump of only one of them.
 *
 * @param fromStumpsM how far from the stumps the ball lands, in metres, towards the bowler. A full toss would land
 *                    behind the stumps, so it can be negative. The stumps are {@link #PITCH_LENGTH_M} apart
 * @param lineCm      how far across the pitch, in centimetres from the middle stump, positive towards the bowler's
 *                    right
 */
public record PitchSpot(double fromStumpsM, double lineCm) {

    /** From one set of stumps to the other. */
    public static final double PITCH_LENGTH_M = 20.12;

    /** Half the width of the stumps, so how far the off and leg stumps are from the middle one. */
    public static final double HALF_STUMPS_CM = 11.43;

    public PitchSpot {
        if (!Double.isFinite(fromStumpsM) || !Double.isFinite(lineCm)) {
            throw new IllegalArgumentException("A spot must be on the pitch, not at " + fromStumpsM + ", " + lineCm);
        }
    }

    /**
     * The spot at the given line for a batter of this hand, so that a bowler can aim at the off stump without knowing
     * which side of the pitch that is.
     *
     * @param offsideCm how far towards the batter's off side, from the middle stump
     */
    public static PitchSpot forBatter(double fromStumpsM, double offsideCm, BattingHand hand) {
        return new PitchSpot(fromStumpsM, offsideCm * offsideSign(hand));
    }

    /**
     * How far towards a batter's off side this spot is, from the middle stump; negative on the leg side. A
     * right-hander's off side is on the left of a bowler running in at them, and a left-hander's on the right.
     */
    public double offsideCm(BattingHand hand) {
        return lineCm * offsideSign(hand);
    }

    /**
     * @return this spot moved by the given amounts
     */
    public PitchSpot plus(double metres, double centimetres) {
        return new PitchSpot(fromStumpsM + metres, lineCm + centimetres);
    }

    private static int offsideSign(BattingHand hand) {
        return hand == BattingHand.LEFT ? 1 : -1;
    }
}
