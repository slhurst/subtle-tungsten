package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;

import java.util.Objects;

/**
 * Where a delivery landed and what the pitch is like there. {@code docs/pitch-model.md} has the plan this is the start
 * of: the pitch has places that play differently, the bowler aims at one, and where the ball lands shapes the ball.
 */
public sealed interface Landing {

    /**
     * A ball whose landing isn't modelled: it's taken to pitch on a good length in line with the stumps, on a pitch
     * that's the same everywhere, which leaves the odds exactly as they were before landings existed.
     */
    Landing NEUTRAL = new Neutral();

    /**
     * See {@link #NEUTRAL}.
     */
    record Neutral() implements Landing {
    }

    /**
     * A ball that was aimed and landed somewhere in particular.
     *
     * @param trajectory where it was aimed, where it landed and what it did
     * @param surface    how the pitch plays where it landed, which may differ from the pitch as a whole
     */
    record Pitched(Trajectory trajectory, PitchAttributes surface) implements Landing {
        public Pitched {
            Objects.requireNonNull(trajectory, "trajectory");
            Objects.requireNonNull(surface, "surface");
        }
    }
}
