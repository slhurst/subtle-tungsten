package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;

/**
 * Works out what a ball does once the bowler has decided what to do with it. {@link Delivering} draws it from the
 * conditions; a physical model of its flight could take its place.
 */
public interface TrajectoryModel {

    /**
     * @param pitch the pitch at the end the ball is bowled towards, which is asked about wherever the ball lands
     * @return the path of the ball
     */
    Trajectory bowl(BowlingSituation situation, BowlingPlan plan, Surface pitch);

    /**
     * What's under a spot.
     */
    @FunctionalInterface
    interface Surface {

        /**
         * @return how the pitch plays there
         */
        PitchAttributes at(PitchSpot spot);

        /**
         * @return which way the ball tends to bounce there, or {@link Bounce#TRUE} if neither
         */
        default Bounce bounceBias(PitchSpot spot) {
            return Bounce.TRUE;
        }
    }
}
