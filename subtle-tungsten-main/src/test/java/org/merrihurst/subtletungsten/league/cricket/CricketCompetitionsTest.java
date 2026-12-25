package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.competition.CompetitionStructure;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.subtletungsten.league.cricket.rules.Rule;
import org.merrihurst.subtletungsten.league.cricket.rules.RuleChange;
import org.merrihurst.subtletungsten.league.cricket.rules.Rulebook;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CricketCompetitionsTest {

    private final CricketCompetitions structure = CricketCompetitions.INSTANCE;

    @Test
    void aSeasonOfFewerFourDayRoundsSchedulesFewerFourDayMatches() {
        Career career = Worlds.founded();
        assertSame(structure, structure.forSeason(career));
        CompetitionStructure cut = structure.forSeason(career.withExtension(Rulebook.EXTENSION, Rulebook.EMPTY
                .with(new RuleChange(career.season(), Rule.FOUR_DAY_ROUNDS, 11, 10))));
        var members = career.competition().members(career.sport().pyramid());
        List<Fixture> full = structure.schedule(Category.MEN, career.season(), members, List.of(), List.of(),
                List.of(), 1, new Random(1));
        List<Fixture> fewer = cut.schedule(Category.MEN, career.season(), members, List.of(), List.of(),
                List.of(), 1, new Random(1));
        assertEquals(fourDay(full) - fourDay(full) / 11, fourDay(fewer));
        assertEquals(full.size() - fourDay(full), fewer.size() - fourDay(fewer));
    }

    private static long fourDay(List<Fixture> fixtures) {
        return fixtures.stream().filter(f -> CricketFormats.FOUR_DAY.equals(f.format())).count();
    }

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
