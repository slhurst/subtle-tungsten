package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.players.BattingHand;

import static org.merrihurst.subtletungsten.model.pitch.PitchSpot.HALF_STUMPS_CM;

/**
 * The line a ball pitches on, as a batter of a given hand sees it, from the leg side to the off side.
 */
public enum Line {
    WIDE_DOWN_LEG,
    /** On or just outside the pads. */
    LEG,
    /** In line with the stumps. */
    STUMPS,
    /**
     * Just outside the off stump, where the batter can't be sure whether to play or leave: the "corridor of
     * uncertainty".
     */
    OFF_CHANNEL,
    WIDE_OUTSIDE_OFF;

    /**
     * How far outside the stumps the off channel and the leg line reach, in centimetres: about a bat's width and a half.
     */
    static final double CHANNEL_CM = 30;

    /**
     * The line of a spot for a batter of this hand. A ball exactly on the edge of the stumps counts as on the stumps.
     */
    public static Line of(PitchSpot spot, BattingHand hand) {
        double offside = spot.offsideCm(hand);
        if (offside < -HALF_STUMPS_CM - CHANNEL_CM) {
            return WIDE_DOWN_LEG;
        } else if (offside < -HALF_STUMPS_CM) {
            return LEG;
        } else if (offside <= HALF_STUMPS_CM) {
            return STUMPS;
        } else if (offside <= HALF_STUMPS_CM + CHANNEL_CM) {
            return OFF_CHANNEL;
        }
        return WIDE_OUTSIDE_OFF;
    }
}
