package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;

import java.util.Objects;

/**
 * What a bowler means to do with a ball, which isn't always what they manage.
 *
 * @param angle  which side of the stumps to bowl from
 * @param target where to land it
 */
public record BowlingPlan(Angle angle, PitchSpot target) {

    public BowlingPlan {
        Objects.requireNonNull(angle, "angle");
        Objects.requireNonNull(target, "target");
    }
}
