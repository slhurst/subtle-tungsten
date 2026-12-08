package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;

import java.util.function.Function;

/**
 * Works out what a ball does once the bowler has decided what to do with it. {@link Delivering} draws it from the
 * conditions; a physical model of its flight could take its place.
 */
public interface TrajectoryModel {

    /**
     * @param surfaceAt how the pitch plays at a spot, which is asked about wherever the ball lands
     * @return the path of the ball
     */
    Trajectory bowl(BowlingSituation situation, BowlingPlan plan, Function<PitchSpot, PitchAttributes> surfaceAt);
}
