package org.merrihurst.subtletungsten.model.pitch;

import java.util.Objects;

/**
 * A rectangle of the pitch, in the same physical units as {@link PitchSpot}.
 *
 * @param centre  its middle
 * @param lengthM how far it stretches along the pitch, in metres
 * @param widthCm how far it stretches across the pitch, in centimetres
 */
public record PitchArea(PitchSpot centre, double lengthM, double widthCm) {

    public PitchArea {
        Objects.requireNonNull(centre, "centre");
        // Written this way round so that NaN is refused too
        if (!(lengthM > 0 && widthCm > 0 && Double.isFinite(lengthM) && Double.isFinite(widthCm))) {
            throw new IllegalArgumentException("An area needs a size, not " + lengthM + " by " + widthCm);
        }
    }

    public boolean contains(PitchSpot spot) {
        return Math.abs(spot.fromStumpsM() - centre.fromStumpsM()) <= lengthM / 2
                && Math.abs(spot.lineCm() - centre.lineCm()) <= widthCm / 2;
    }
}
