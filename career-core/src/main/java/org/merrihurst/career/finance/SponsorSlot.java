package org.merrihurst.career.finance;

import java.util.Objects;

/**
 * One thing a club has to sell to a sponsor.
 *
 * @param stand the stand whose name it is, for a kind sold once for each stand ({@link SlotType#perStand()}), and
 *              otherwise {@code null}
 */
public record SponsorSlot(SlotType type, String stand) {
    public SponsorSlot {
        Objects.requireNonNull(type, "type");
        if (type.perStand() != (stand != null)) {
            throw new IllegalArgumentException("A stand's name, and only that, is for a particular stand");
        }
    }
}
