package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.finance.SlotType;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MoneySponsorTest {

    private static Sponsorship deal(SlotType type, String sponsor, int first, int seasons) {
        return Sponsorship.of(new SponsorOffer(new SponsorSlot(type, null), sponsor, seasons, 1_000, 0, 0, 0, false),
                first, CountyPyramid.TWO);
    }

    @Test
    void shirtSponsorIsTheOneWhoseDealRunsThisSeason() {
        Money money = new Money(Map.of(), Map.of(7, List.of(deal(SlotType.BOUNDARY_BOARDS, "Wrenfold Tools", 2030, 3),
                deal(SlotType.SHIRT, "Quillgate Brewery", 2030, 2), deal(SlotType.SHIRT, "Larchmere Cider", 2032, 2))),
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
        assertEquals(Optional.of("Quillgate Brewery"), money.sponsor(7, SlotType.SHIRT, 2031));
        assertEquals(Optional.of("Larchmere Cider"), money.sponsor(7, SlotType.SHIRT, 2032));
        assertEquals(Optional.of("Wrenfold Tools"), money.sponsor(7, SlotType.BOUNDARY_BOARDS, 2030));
        assertEquals(Optional.empty(), money.sponsor(7, SlotType.SHIRT, 2029));
        assertEquals(Optional.empty(), money.sponsor(8, SlotType.SHIRT, 2031));
    }
}
