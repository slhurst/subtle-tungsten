package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.versus.CupRound;
import org.merrihurst.subtletungsten.league.versus.GroundGrading;
import org.junit.jupiter.api.Test;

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
}
