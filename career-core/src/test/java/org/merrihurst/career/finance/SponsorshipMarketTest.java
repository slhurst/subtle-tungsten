package org.merrihurst.career.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Tiers;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SponsorshipMarketTest {

    private static final Ground GROUND = TypicalGround.of(Tiers.SECOND);
    private static final SponsorSlot SHIRT = new SponsorSlot(SlotType.SHIRT, null);
    /** The core's own kinds, the stands' names among them, and one a sport adds. */
    private static final SponsorSlots KINDS = new SponsorSlots(List.of(SlotType.SHIRT, SlotType.KIT,
            SlotType.GROUND_NAME, SlotType.STAND_NAME, new SlotType("LIVERY", "Car livery", 1.1)));

    private static SponsorOffer offer(long fee, int seasons, boolean release) {
        return new SponsorOffer(SHIRT, "Otterwick Foods " + fee, seasons, fee, 100, 50, 25, release);
    }

    @Test
    void everyStandHasItsOwnName() {
        List<SponsorSlot> slots = SponsorshipMarket.vacant(GROUND, KINDS, List.of(), 1900);
        // The ground's two stands are named one at a time
        assertEquals(KINDS.all().size() + 1, slots.size());
        assertEquals(List.of("SHIRT", "KIT", "GROUND_NAME", "STAND_NAME", "STAND_NAME", "LIVERY"),
                slots.stream().map(s -> s.type().key()).toList());
        assertFalse(SponsorshipMarket.vacant(GROUND, KINDS, List.of(Sponsorship.of(offer(1, 2, false), 1900, Tiers.SECOND)), 1901)
                .contains(SHIRT));
        assertTrue(SponsorshipMarket.vacant(GROUND, KINDS, List.of(Sponsorship.of(offer(1, 2, false), 1900, Tiers.SECOND)), 1902)
                .contains(SHIRT));
        assertThrows(IllegalArgumentException.class, () -> new SponsorSlot(SlotType.STAND_NAME, null));
        assertThrows(IllegalArgumentException.class, () -> new SponsorSlot(SlotType.KIT, "North"));
    }

    @Test
    void offersAreDifferentSponsorsAndRepeatableFromASeed() {
        Set<String> taken = new HashSet<>();
        Random random = new Random(3);
        for (int i = 0; i < 300; i++) {
            List<SponsorOffer> offers = SponsorshipMarket.offers(SHIRT, Tiers.SECOND, Popularity.ORDINARY, 0,
                    taken, random);
            assertFalse(offers.isEmpty());
            for (SponsorOffer offer : offers) {
                assertFalse(taken.contains(offer.sponsor()));
                assertTrue(offer.seasons() >= 1 && offer.seasons() <= 5);
            }
            if (taken.size() < 200) {
                offers.forEach(o -> taken.add(o.sponsor()));
            }
        }
        assertEquals(SponsorshipMarket.offers(SHIRT, Tiers.FIRST, Popularity.ORDINARY, 0, Set.of(), new Random(1)),
                SponsorshipMarket.offers(SHIRT, Tiers.FIRST, Popularity.ORDINARY, 0, Set.of(), new Random(1)));
    }

    @Test
    void slotsAreWorthMoreHigherUpAndInTheCup() {
        long two = SponsorshipMarket.value(SlotType.SHIRT, Tiers.SECOND, Popularity.ORDINARY, 0);
        assertTrue(SponsorshipMarket.value(SlotType.SHIRT, Tiers.FIRST, Popularity.ORDINARY, 0) > two);
        assertTrue(SponsorshipMarket.value(SlotType.SHIRT, Tiers.SECOND, new Popularity(80), 0) > two);
        assertTrue(SponsorshipMarket.value(SlotType.SHIRT, Tiers.SECOND, Popularity.ORDINARY, 3) > two);
    }

    @Test
    void promotionAndTrophiesPayBonuses() {
        SponsorSeasonEnd end = SponsorshipMarket.seasonEnd(
                List.of(Sponsorship.of(offer(1_000, 3, false), 1900, Tiers.SECOND), Sponsorship.of(offer(10, 1, false), 1901, Tiers.SECOND)),
                1900, Tiers.SECOND, Tiers.FIRST, true);
        assertEquals(List.of(100L, 50L), end.bonuses().stream().map(Cash::amount).toList());
        assertEquals(2, end.deals().size());
    }

    @Test
    void relegationCutsFeesAndReleasesSomeSponsors() {
        SponsorSeasonEnd end = SponsorshipMarket.seasonEnd(
                List.of(Sponsorship.of(offer(1_000, 3, false), 1900, Tiers.SECOND), Sponsorship.of(offer(2_000, 3, true), 1900, Tiers.SECOND),
                        Sponsorship.of(offer(3_000, 1, false), 1900, Tiers.SECOND)),
                1900, Tiers.SECOND, Tiers.THIRD, false);
        assertEquals(1, end.deals().size());
        assertEquals(750, end.deals().getFirst().annualFee());
        assertTrue(end.bonuses().isEmpty());
    }

    @Test
    void sponsorWhoSignedAClubLowerDownKeepsPayingInFullWhenItGoesBack() {
        List<Sponsorship> signed = List.of(Sponsorship.of(offer(1_000, 5, true), 1900, Tiers.SECOND));
        List<Sponsorship> up = SponsorshipMarket.seasonEnd(signed, 1900, Tiers.SECOND, Tiers.FIRST, false).deals();
        List<Sponsorship> back = SponsorshipMarket.seasonEnd(up, 1901, Tiers.FIRST, Tiers.SECOND, false).deals();
        assertEquals(signed, back);
    }

    @Test
    void eachDivisionBelowTheOneSignedInCutsTheFeeAndGoingBackUpRestoresIt() {
        List<Sponsorship> signed = List.of(Sponsorship.of(offer(1_000, 5, false), 1900, Tiers.SECOND));
        List<Sponsorship> one = SponsorshipMarket.seasonEnd(signed, 1900, Tiers.SECOND, Tiers.THIRD, false).deals();
        List<Sponsorship> two = SponsorshipMarket.seasonEnd(one, 1901, Tiers.THIRD, Tiers.FOURTH, false).deals();
        List<Sponsorship> stayed = SponsorshipMarket.seasonEnd(two, 1902, Tiers.FOURTH, Tiers.FOURTH, false).deals();
        List<Sponsorship> up = SponsorshipMarket.seasonEnd(stayed, 1903, Tiers.FOURTH, Tiers.SECOND, false).deals();
        assertEquals(List.of(750L, 562L, 562L, 1_000L), Stream.of(one, two, stayed, up)
                .map(d -> d.getFirst().annualFee()).toList());
    }

    @Test
    void dealSavedWithoutADivisionCountsAsSignedInTheOneJustPlayed() {
        SponsorOffer terms = offer(1_000, 5, false);
        List<Sponsorship> old = List.of(new Sponsorship(terms, 750, 1900, 1904, null));
        Sponsorship promoted = SponsorshipMarket.seasonEnd(old, 1900, Tiers.THIRD, Tiers.SECOND, false)
                .deals().getFirst();
        assertEquals(750, promoted.annualFee());
        assertEquals(Tiers.THIRD, promoted.signedIn());
        assertEquals(750, SponsorshipMarket.seasonEnd(old, 1900, Tiers.THIRD, Tiers.FOURTH, false)
                .deals().getFirst().annualFee(), "a fee already cut isn't cut again for the same drop");
    }

    @Test
    void computerClubsTakeTheBestOffer() {
        assertEquals(offer(100, 3, false), ComputerClubPolicy.bestOffer(
                List.of(offer(99, 5, false), offer(100, 1, false), offer(100, 3, false), offer(102, 5, true)))
                .orElseThrow());
        assertTrue(ComputerClubPolicy.bestOffer(List.of()).isEmpty());
    }
}
