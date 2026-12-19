package org.merrihurst.career.finance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

class SponsorSlotsTest {

    private static final SlotType LIVERY = new SlotType("LIVERY", "Car livery", 1.1);

    @Test
    void aKindIsFoundByItsKey() {
        SponsorSlots kinds = new SponsorSlots(List.of(SlotType.SHIRT, LIVERY));
        assertEquals(LIVERY, kinds.named("LIVERY"));
        assertEquals(SlotType.SHIRT, kinds.named("SHIRT"));
        assertThrows(IllegalArgumentException.class, () -> kinds.named("KIT"));
        assertEquals(1, kinds.place(LIVERY));
        assertThrows(IllegalArgumentException.class, () -> kinds.place(SlotType.KIT));
    }

    @Test
    void twoKindsCantShareAKey() {
        assertThrows(IllegalArgumentException.class, () -> new SponsorSlots(List.of(LIVERY,
                new SlotType("LIVERY", "Livery", 1))));
        assertThrows(IllegalArgumentException.class, () -> new SponsorSlots(List.of()));
    }

    @Test
    void aKindNeedsAKeyAWorthAndAStandInItsLabelOnlyIfSoldByTheStand() {
        assertThrows(IllegalArgumentException.class, () -> new SlotType(" ", "Car livery", 1));
        assertThrows(IllegalArgumentException.class, () -> new SlotType("LIVERY", "Car livery", 0));
        assertThrows(IllegalArgumentException.class, () -> new SlotType("LIVERY", "Car livery", 1, true));
        assertThrows(IllegalArgumentException.class, () -> new SlotType("STAND", "The %s", 1, false));
        assertThrows(IllegalArgumentException.class, () -> new SponsorSlot(SlotType.STAND_NAME, null));
        assertThrows(IllegalArgumentException.class, () -> new SponsorSlot(LIVERY, "North"));
    }
}
