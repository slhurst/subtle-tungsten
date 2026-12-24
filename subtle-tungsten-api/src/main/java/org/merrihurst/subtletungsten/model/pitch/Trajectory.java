package org.merrihurst.subtletungsten.model.pitch;

import java.util.Objects;

/**
 * The path of one delivery, from where the bowler meant it to land to what it did off the pitch. It's qualitative for
 * now (where it landed, and how far it moved in the air and off the pitch), but in physical units, so that a later
 * physical model of the ball's flight can fill in the same record. {@code docs/pitch-model.md} has that idea.
 *
 * @param angle       which side of the stumps it was bowled from
 * @param target      where the bowler aimed to land it
 * @param landed      where it landed, which differs from the target by how far the bowler missed and by the swing
 * @param swingCm     how far it moved in the air before landing, in centimetres, positive towards the bowler's right
 *                    as {@link PitchSpot#lineCm()} is
 * @param deviationCm how far it moved off the pitch by the time it reached the batter, in centimetres, the same way
 * @param bounce      how it bounced compared with what its length promised
 * @param variation   what kind of ball it was, and whether the batter picked it. {@code OverCalculator} fills it in, as
 *                    whether a ball is picked isn't up to its path
 */
public record Trajectory(Angle angle, PitchSpot target, PitchSpot landed, double swingCm, double deviationCm,
                         Bounce bounce, Variation variation) {

    public Trajectory {
        Objects.requireNonNull(angle, "angle");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(landed, "landed");
        Objects.requireNonNull(bounce, "bounce");
        Objects.requireNonNull(variation, "variation");
        if (!Double.isFinite(swingCm) || !Double.isFinite(deviationCm)) {
            throw new IllegalArgumentException("Swing and deviation must be finite: " + swingCm + ", " + deviationCm);
        }
    }

    /**
     * A stock ball's path.
     */
    public Trajectory(Angle angle, PitchSpot target, PitchSpot landed, double swingCm, double deviationCm,
                      Bounce bounce) {
        this(angle, target, landed, swingCm, deviationCm, bounce, Variation.STOCK);
    }

    public Trajectory withVariation(Variation variation) {
        return new Trajectory(angle, target, landed, swingCm, deviationCm, bounce, variation);
    }
}
