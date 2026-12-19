package org.merrihurst.career.commerce;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.LedgerCategory;
import org.merrihurst.career.finance.LedgerLine;
import org.merrihurst.career.finance.SlotType;
import org.merrihurst.career.finance.SponsorSlot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LabelsTest {

    @Test
    void concessionsAreNamedForWhatIsSold() {
        assertEquals("Food and drink", Labels.category(LedgerCategory.CATERING));
        assertEquals("Programmes and the club shop", Labels.category(LedgerCategory.MERCHANDISE));
        assertEquals("Gate", Labels.category(LedgerCategory.GATE));
    }

    @Test
    void sponsorsThatSellAtTheGroundSaySo() {
        SponsorSlot boards = new SponsorSlot(SlotType.GROUND_NAME, null);
        SponsorSlot kit = new SponsorSlot(SlotType.KIT, null);
        assertTrue(Labels.perk(boards, "Quillgate Brewery").contains("20% more on food and drink"));
        assertTrue(Labels.perk(kit, "Quillgate Sportswear").contains("30% more on merchandise"));
        assertNull(Labels.perk(boards, "Quillgate Sportswear"));
        assertNull(Labels.perk(kit, "Quillgate Insurance"));
    }

    @Test
    void aSlotIsNamedAsItsSportCallsIt() {
        assertEquals("Main shirt", Labels.slot(new SponsorSlot(SlotType.SHIRT, null)));
        assertEquals("Name of the Pit Lane Stand", Labels.slot(new SponsorSlot(SlotType.STAND_NAME, "Pit Lane Stand")));
        assertEquals("Car livery", Labels.slot(new SponsorSlot(new SlotType("LIVERY", "Car livery", 1), null)));
        assertEquals("LIVERY||Wrenfold Oils",
                Labels.key(new SponsorSlot(new SlotType("LIVERY", "Car livery", 1), null), "Wrenfold Oils"));
    }

    @Test
    void aLineFromBeyondTheCareerIsNamedFromItsName() {
        LedgerLine development = new LedgerLine() {
            @Override
            public String name() {
                return "CAR_DEVELOPMENT";
            }

            @Override
            public boolean income() {
                return false;
            }

            @Override
            public int place() {
                return 0;
            }
        };

        assertEquals("Car development", Labels.category(development));
    }
}
