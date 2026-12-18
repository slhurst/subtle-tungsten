package org.merrihurst.subtletungsten.league.sport;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketGlossary;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GlossaryTest {

    @Test
    void aSentenceEntryMustEndAsOne() {
        // The staff page follows the coaching entry with its next sentence, so one without a full stop would run on
        assertThrows(IllegalArgumentException.class, () -> new Glossary("The driver coach brings on racecraft"));
        assertThrows(NullPointerException.class, () -> new Glossary(null));
        assertDoesNotThrow(() -> new Glossary(CricketGlossary.GLOSSARY.coaching()));
        assertDoesNotThrow(() -> new Glossary("The driver coach brings on racecraft. "), "a space after it is still one");
    }
}
