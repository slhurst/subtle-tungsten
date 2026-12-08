package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.model.pitch.End;

import java.util.List;

/**
 * What can be seen on the pitch, for the page to draw. Places are given as in
 * {@link org.merrihurst.subtletungsten.model.pitch.PitchSpot}: from the stumps at their own end, with the line as a
 * bowler sees it when bowling towards that end.
 *
 * @param facing the end the latest over was bowled towards, which the page draws at the batter's end until a ball says
 *               otherwise
 * @param marks  the cracks, rough and patches there are to see, at both ends
 */
public record PitchMap(End facing, List<Mark> marks) {

    public enum Kind {
        CRACK, ROUGH, LOW_PATCH, HIGH_SPOT
    }

    /**
     * @param end      the end of the pitch it's at
     * @param lengthM  how far it stretches along the pitch, in metres
     * @param widthCm  how far it stretches across the pitch, in centimetres
     * @param strength how much it stands out, from 0 to 1
     */
    public record Mark(Kind kind, End end, double fromStumpsM, double lineCm, double lengthM, double widthCm,
                       double strength) {
    }
}
