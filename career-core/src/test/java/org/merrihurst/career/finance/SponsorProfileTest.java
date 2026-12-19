package org.merrihurst.career.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.sport.Glossary;

import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class SponsorProfileTest {

    private static final Glossary.SponsorLines LINES =
            new Glossary.SponsorLines("keen to be seen at the races", "its founder raced in %d");

    @Test
    void sameNameIsAlwaysTheSameSponsor() {
        assertEquals(SponsorProfile.of("Quillgate Brewery"), SponsorProfile.of("Quillgate Brewery"));
    }

    @Test
    void tradeComesFromTheName() {
        assertEquals("brewery", SponsorProfile.of("Quillgate Brewery").trade());
        assertEquals("building society", SponsorProfile.of("Wrenmere Building Society").trade());
        assertEquals("firm", SponsorProfile.of("Somebody").trade());
    }

    @Test
    void everyTradeASponsorCanHaveIsNamed() {
        for (String trade : SponsorNames.TRADES) {
            assertNotEquals("firm", SponsorProfile.of("Quillgate " + trade).trade(), trade);
        }
    }

    @Test
    void describesItselfInALine() {
        SponsorProfile profile = SponsorProfile.of("Quillgate Brewery");
        String description = profile.description(LINES);
        assertTrue(description.matches("An? " + profile.town() + " brewery, .+"), description);
        assertFalse(description.contains("%d"), description);
        assertEquals(Character.toLowerCase(description.charAt(0)) + description.substring(1),
                profile.kind() + ", " + profile.trait().in(LINES));
    }

    @Test
    void theSportWordsItsOwnLines() {
        assertEquals("keen to be seen at the races", new SponsorProfile.Trait(4, 1900).in(LINES));
        assertEquals("its founder raced in 1950", new SponsorProfile.Trait(12, 1950).in(LINES));
        assertEquals("family firm since 1882", new SponsorProfile.Trait(0, 1882).in(LINES));
        assertThrows(IndexOutOfBoundsException.class, () -> new SponsorProfile.Trait(14, 1900));
    }

    @Test
    void badgeIsInTheSponsorsColoursWithItsInitials() {
        SponsorProfile.Badge badge = SponsorProfile.of("Quillgate Brewery").badge();
        assertEquals("QB", badge.initials());
        assertTrue(badge.colour().matches("#[0-9a-f]{6}"), badge.colour());
        assertTrue(badge.trim().matches("#[0-9a-f]{6}"), badge.trim());
        assertNotEquals(badge.colour(), badge.trim());
        assertTrue(badge.path().startsWith("M"), badge.path());
        assertEquals("S", SponsorProfile.initials("somebody"));
        assertEquals("WB", SponsorProfile.initials("Wrenmere Building Society"));
    }

    @Test
    void sponsorsAreVaried() {
        Set<String> towns = new HashSet<>();
        Set<String> characters = new HashSet<>();
        Set<String> brands = new HashSet<>();
        SplittableRandom random = new SplittableRandom(1);
        for (int i = 0; i < 200; i++) {
            SponsorProfile profile = SponsorProfile.of(SponsorNames.draw(Set.of(), random));
            towns.add(profile.town());
            characters.add(profile.trait().in(LINES).replaceAll("\\d+", ""));
            assertNotEquals("firm", profile.trade(), profile.name());
            brands.add(profile.badge().colour() + profile.badge().shape());
        }
        assertTrue(towns.size() > 15, towns.toString());
        assertTrue(characters.size() > 10, characters.toString());
        assertTrue(brands.size() > 30, brands.toString());
    }
}
