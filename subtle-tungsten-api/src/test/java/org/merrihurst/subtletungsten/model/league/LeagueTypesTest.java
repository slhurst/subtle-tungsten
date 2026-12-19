package org.merrihurst.subtletungsten.model.league;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LeagueTypesTest {

    private static final Division DIVISION = PyramidTest.LADDER.divisions().getFirst();

    @Test
    void groundHoldsWhatItsStandsDo() {
        Ground ground = new Ground(1, "The Meadow", List.of(new Stand("North", 100), new Stand("South", 50)), false, 1,
                0, PitchType.BALANCED, 70);
        assertEquals(150, ground.capacity());
        assertThrows(IllegalArgumentException.class, () -> new Stand("East", -1));
    }

    @Test
    void fixtureIsInADivisionOrACupRound() {
        Fixture league = new Fixture(1, 2027, 1, CompetitionFormat.T20, DIVISION, 0, 1, 2, false);
        Fixture cup = new Fixture(2, 2027, 1, CompetitionFormat.ONE_DAY, null, 3, 1, 2, false);
        assertFalse(league.isCup());
        assertTrue(cup.isCup());
        assertTrue(cup.involves(1));
        assertTrue(cup.involves(2));
        assertFalse(cup.involves(3));
        assertThrows(IllegalArgumentException.class,
                () -> new Fixture(3, 2027, 1, CompetitionFormat.T20, null, 0, 1, 2, false));
        assertThrows(IllegalArgumentException.class,
                () -> new Fixture(3, 2027, 1, CompetitionFormat.T20, DIVISION, 1, 1, 2, false));
        assertThrows(IllegalArgumentException.class,
                () -> new Fixture(3, 2027, 1, CompetitionFormat.T20, DIVISION, 0, 1, 1, false));
        assertThrows(IllegalArgumentException.class,
                () -> new Fixture(3, 2027, 1, CompetitionFormat.T20, null, -1, 1, 2, false));
    }

    @Test
    void rivalryRunsBothWays() {
        Rivalry rivalry = new Rivalry(1, 2, 10);
        assertTrue(rivalry.between(1, 2));
        assertTrue(rivalry.between(2, 1));
        assertFalse(rivalry.between(1, 3));
        assertFalse(rivalry.between(3, 1));
    }

    @Test
    void recordsKeepWhatTheyAreGiven() {
        Club club = new Club(1, "Kent", "Kent", ClubKind.COUNTY, Region.SOUTH, 1_800_000, 1870, "#800000", "#ffffff");
        assertEquals("Kent", club.name());
        FixtureResult result = new FixtureResult(1, Classification.level(Classification.Status.UNFINISHED, 1, 2),
                List.of(new PlayerPerformance(1, 1, new PlayerPerformance.Figures() {
                })), "Drawn", 4,
                new FixtureResult.Detail() {
                });
        assertEquals(1, result.performances().size());
        Athlete athlete = new NamedAthlete("A Name");
        assertEquals("A Name", new LeaguePlayer(1, athlete, 20, "English", false, 60).name());
        assertEquals(500, new Contract(1, 1, 500, 2027, true).annualWage());
    }
}
