package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;

import java.util.Objects;

/**
 * What a bowler means to do with a ball, which isn't always what they manage.
 *
 * @param angle  which side of the stumps to bowl from, and how wide on the crease
 * @param target where to land it
 * @param setUp  the ball the earlier ones in the over have set the batter up for, if this is it (see
 *               {@link SetUps}), or {@link SetUp.Kind#NONE}
 */
public record BowlingPlan(Angle angle, PitchSpot target, SetUp.Kind setUp) {

    public BowlingPlan {
        Objects.requireNonNull(angle, "angle");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(setUp, "setUp");
    }

    /**
     * An ordinary ball, which nothing has set up.
     */
    public BowlingPlan(Angle angle, PitchSpot target) {
        this(angle, target, SetUp.Kind.NONE);
    }
}
