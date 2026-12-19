package org.merrihurst.career.sport;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketGlossary;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GlossaryTest {

    private static final Glossary.SponsorLines LINES = CricketGlossary.GLOSSARY.sponsorLines();

    @Test
    void aSentenceEntryMustEndAsOne() {
        // The staff page follows the coaching entry with its next sentence, so one without a full stop would run on
        assertThrows(IllegalArgumentException.class, () -> new Glossary("The driver coach brings on racecraft", "Drivers", LINES, "factory"));
        assertThrows(NullPointerException.class, () -> new Glossary(null, "Drivers", LINES, "factory"));
        assertDoesNotThrow(() -> new Glossary(CricketGlossary.GLOSSARY.coaching(), "Drivers", LINES, "factory"));
        assertDoesNotThrow(() -> new Glossary("The driver coach brings on racecraft. ", "Drivers", LINES, "factory"), "a space after it is still one");
    }

    @Test
    void everyEntryIsNeeded() {
        assertThrows(NullPointerException.class, () -> new Glossary("The engineers set the car up.", null, LINES, "factory"));
    }

    @Test
    void aSponsorsFounderLineNamesAYear() {
        assertThrows(IllegalArgumentException.class, () -> new Glossary.SponsorLines("keen", "its founder raced"));
        assertThrows(NullPointerException.class, () -> new Glossary.SponsorLines(null, "its founder raced in %d"));
    }
}
