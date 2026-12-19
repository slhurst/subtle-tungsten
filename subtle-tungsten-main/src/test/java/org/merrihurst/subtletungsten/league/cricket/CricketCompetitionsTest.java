package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.versus.CupRound;
import org.merrihurst.subtletungsten.league.versus.GroundGrading;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CricketCompetitionsTest {

    private final CricketCompetitions structure = CricketCompetitions.INSTANCE;

    @Test
    void theCupEndsInItsFinal() {
        assertEquals(CupRound.values().length, structure.cupRounds());
        assertTrue(structure.isFinal(CupRound.FINAL.number()));
        assertFalse(structure.isFinal(CupRound.SEMI_FINAL.number()));
        assertEquals("Quarter-finals", structure.cupRoundLabel(CupRound.QUARTER_FINAL.number()));
    }

    @Test
    void aWomensDivisionAsksLessOfAGroundThanTheMensItStandsWith() {
        assertEquals(GroundGrading.STANDARD.requirementOf(CountyPyramid.ONE), structure.requirementOf(CountyPyramid.ONE));
        assertEquals(GroundGrading.STANDARD.requirementOf(CountyPyramid.THREE),
                structure.requirementOf(CountyPyramid.WOMEN_PREMIER));
    }

    @Test
    void theMensAndTheWomensCupsHaveNamesOfTheirOwn() {
        assertEquals("Challenge Cup", structure.cupName(Category.MEN));
        assertEquals("Women's Cup", structure.cupName(Category.WOMEN));
    }

    @Test
    void theSideAtHomeHostsAndIsBilledFirst() {
        Fixture match = new Fixture(1, 2027, 1, CricketFormats.T20, CountyPyramid.ONE, 0, 7, 9, false);
        assertEquals(OptionalInt.of(7), structure.host(match));
        assertTrue(structure.hosts(match, 7));
        assertFalse(structure.hosts(match, 9));
        assertEquals("Club 7 v Club 9", structure.billing(match, id -> "Club " + id));
    }

    @Test
    void nobodyHostsAtANeutralVenue() {
        Fixture fin = new Fixture(1, 2027, 20, CricketFormats.ONE_DAY, null, CupRound.FINAL.number(), 7, 9, true);
        assertEquals(OptionalInt.empty(), structure.host(fin));
        assertFalse(structure.hosts(fin, 7));
        assertEquals("Club 7 v Club 9", structure.billing(fin, id -> "Club " + id));
    }
}
