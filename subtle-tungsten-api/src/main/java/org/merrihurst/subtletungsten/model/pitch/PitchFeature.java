package org.merrihurst.subtletungsten.model.pitch;

import org.merrihurst.subtletungsten.model.PitchAttributes;

import java.util.Objects;

/**
 * A place where the pitch plays differently from the rest of it.
 */
public sealed interface PitchFeature {

    /**
     * @return the end it's at, so the one a ball must be bowled towards to land on it
     */
    End end();

    PitchArea area();

    /**
     * @param surface  how the pitch would play there without this feature
     * @param progress how far through the match it is, from 0 to 1
     * @return how it plays there with it
     */
    PitchAttributes affect(PitchAttributes surface, double progress);

    /**
     * @return which way it tends to make the ball bounce
     */
    Bounce bounceBias();

    /**
     * A crack, which moves the ball sideways. It's closed at the start and opens as the pitch dries.
     */
    record Crack(End end, PitchArea area) implements PitchFeature {
        public Crack {
            Objects.requireNonNull(end, "end");
            Objects.requireNonNull(area, "area");
        }

        @Override
        public PitchAttributes affect(PitchAttributes surface, double progress) {
            double open = Math.clamp(progress, 0, 1);
            return add(surface, 30 * open, 20 * open, 15 * open);
        }

        @Override
        public Bounce bounceBias() {
            return Bounce.TRUE;
        }
    }

    /**
     * A patch where the ball tends to keep low.
     */
    record LowPatch(End end, PitchArea area) implements PitchFeature {
        public LowPatch {
            Objects.requireNonNull(end, "end");
            Objects.requireNonNull(area, "area");
        }

        @Override
        public PitchAttributes affect(PitchAttributes surface, double progress) {
            return uneven(surface, progress);
        }

        @Override
        public Bounce bounceBias() {
            return Bounce.KEPT_LOW;
        }
    }

    /**
     * A spot where the ball tends to kick.
     */
    record HighSpot(End end, PitchArea area) implements PitchFeature {
        public HighSpot {
            Objects.requireNonNull(end, "end");
            Objects.requireNonNull(area, "area");
        }

        @Override
        public PitchAttributes affect(PitchAttributes surface, double progress) {
            return uneven(surface, progress);
        }

        @Override
        public Bounce bounceBias() {
            return Bounce.STEEP;
        }
    }

    /**
     * Patches are there from the start, and play more as they're bowled on.
     */
    private static PitchAttributes uneven(PitchAttributes surface, double progress) {
        return add(surface, 0, 15 + 15 * Math.clamp(progress, 0, 1), 0);
    }

    private static PitchAttributes add(PitchAttributes surface, double seam, double bounce, double spin) {
        return new PitchAttributes(
                (int) Math.clamp(Math.round(surface.seamMovement() + seam), 0, 100),
                (int) Math.clamp(Math.round(surface.unevenBounce() + bounce), 0, 100),
                (int) Math.clamp(Math.round(surface.spin() + spin), 0, 100));
    }
}
