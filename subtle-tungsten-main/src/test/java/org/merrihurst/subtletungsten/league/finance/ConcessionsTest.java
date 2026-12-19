package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcessionsTest {

    private static Sponsorship deal(SlotType slot, String sponsor) {
        return Sponsorship.of(new SponsorOffer(new SponsorSlot(slot, null), sponsor, 2, 10_000, 0, 0, 20, false),
                1900, CountyPyramid.TWO);
    }

    private static Concessions ordinary(List<Sponsorship> deals) {
        return Concessions.of(CountyPyramid.TWO, new Popularity(Popularity.TYPICAL), deals, 1900);
    }

    @Test
    void anOrdinaryCrowdSpendsWhatItsDivisionDoes() {
        Concessions spend = ordinary(List.of());
        TierEconomics tier = TierEconomics.of(CountyPyramid.TWO);
        assertEquals(tier.cateringPerHead(), spend.foodAndDrink(CricketFormats.ONE_DAY, Weather.Sky.CLOUDY), 1e-9);
        assertEquals(tier.merchandisePerHead(), spend.merchandise(CricketFormats.ONE_DAY), 1e-9);
        assertEquals(tier.cateringPerHead() + tier.merchandisePerHead(), spend.perHead(CricketFormats.ONE_DAY),
                1e-9);
    }

    @Test
    void aSunnyT20SellsMostAndAGreyFourDayDayLeast() {
        Concessions spend = ordinary(List.of());
        double sunnyT20 = spend.foodAndDrink(CricketFormats.T20, Weather.Sky.CLEAR);
        double greyFourDay = spend.foodAndDrink(CricketFormats.FOUR_DAY, Weather.Sky.OVERCAST);
        assertTrue(sunnyT20 > spend.foodAndDrink(CricketFormats.ONE_DAY, null));
        assertTrue(greyFourDay < spend.foodAndDrink(CricketFormats.FOUR_DAY, null));
        assertTrue(spend.merchandise(CricketFormats.T20) > spend.merchandise(CricketFormats.FOUR_DAY));
    }

    @Test
    void popularClubsSellMoreInTheShopButNotAtTheBar() {
        Concessions ordinary = ordinary(List.of());
        Concessions popular = Concessions.of(CountyPyramid.TWO, new Popularity(95), List.of(), 1900);
        assertTrue(popular.merchandise(CricketFormats.T20) > ordinary.merchandise(CricketFormats.T20) * 1.5);
        assertEquals(ordinary.foodAndDrink(CricketFormats.T20, null),
                popular.foodAndDrink(CricketFormats.T20, null), 1e-9);
    }

    @Test
    void aBrewerySponsorSellsMoreDrink() {
        Concessions spend = ordinary(List.of(deal(SlotType.BOUNDARY_BOARDS, "Quillgate Brewery")));
        assertTrue(spend.caterer());
        assertEquals(TierEconomics.of(CountyPyramid.TWO).cateringPerHead() * Concessions.CATERER_LIFT,
                spend.foodAndDrink(CricketFormats.ONE_DAY, null), 1e-9);
        assertFalse(spend.outfitter());
    }

    @Test
    void onlyASportswearKitSupplierStocksTheShop() {
        assertTrue(ordinary(List.of(deal(SlotType.KIT, "Quillgate Sportswear"))).outfitter());
        assertFalse(ordinary(List.of(deal(SlotType.SHIRT, "Quillgate Sportswear"))).outfitter());
        assertFalse(ordinary(List.of(deal(SlotType.KIT, "Quillgate Insurance"))).outfitter());
        assertEquals(TierEconomics.of(CountyPyramid.TWO).merchandisePerHead() * Concessions.OUTFITTER_LIFT,
                ordinary(List.of(deal(SlotType.KIT, "Quillgate Sportswear"))).merchandise(CricketFormats.ONE_DAY),
                1e-9);
    }

    @Test
    void aDealOutOfItsSeasonsDoesNothing() {
        Concessions spend = Concessions.of(CountyPyramid.TWO, Popularity.ORDINARY,
                List.of(deal(SlotType.GROUND_NAME, "Quillgate Brewery")), 1950);
        assertFalse(spend.caterer());
    }

    @Test
    void anAmateurCrowdBuysNothing() {
        Concessions spend = Concessions.of(new Support(100_000, Popularity.ORDINARY, null));
        assertEquals(0, spend.perHead(CricketFormats.T20), 1e-9);
    }

    @Test
    void everyTradeThatSellsAtTheGroundIsOneASponsorCanHave() {
        // The trades are matched by name, so a renamed trade in SponsorProfile would quietly stop counting
        for (String sponsor : List.of("Quillgate Brewery", "Quillgate Cider", "Quillgate Foods", "Quillgate Dairies")) {
            assertTrue(Concessions.caterer(sponsor), sponsor);
        }
        assertTrue(Concessions.outfitter("Quillgate Sportswear"));
        assertFalse(Concessions.caterer("Quillgate Motors"));
    }
}
