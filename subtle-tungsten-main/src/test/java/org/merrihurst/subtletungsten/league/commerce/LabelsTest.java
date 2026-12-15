package org.merrihurst.subtletungsten.league.commerce;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.SlotType;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;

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
        SponsorSlot boards = new SponsorSlot(SlotType.BOUNDARY_BOARDS, null);
        SponsorSlot kit = new SponsorSlot(SlotType.KIT, null);
        assertTrue(Labels.perk(boards, "Quillgate Brewery").contains("20% more on food and drink"));
        assertTrue(Labels.perk(kit, "Quillgate Sportswear").contains("30% more on merchandise"));
        assertNull(Labels.perk(boards, "Quillgate Sportswear"));
        assertNull(Labels.perk(kit, "Quillgate Insurance"));
    }
}
