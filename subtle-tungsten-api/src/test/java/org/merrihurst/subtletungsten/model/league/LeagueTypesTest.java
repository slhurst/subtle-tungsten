package org.merrihurst.subtletungsten.model.league;

import org.merrihurst.subtletungsten.model.result.ScoreSummary;
import org.merrihurst.subtletungsten.model.result.SideScore;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LeagueTypesTest {

    @Test
    void groundHoldsWhatItsStandsDo() {
        Ground ground = new Ground(1, "The Meadow", List.of(new Stand("North", 100), new Stand("South", 50)), false, 1,
                0, PitchType.BALANCED, 70);
        assertEquals(150, ground.capacity());
        assertThrows(IllegalArgumentException.class, () -> new Stand("East", -1));
    }

    @Test
    void topDivisionIsTheCountyChampionshipAndTheRestAreNumberedBelowIt() {
        assertEquals("County Championship", Division.ONE.label());
        assertEquals("County Championship", Division.ONE.shortLabel());
        assertEquals("the County Championship", Division.ONE.inSentence());
        assertEquals("League Division One", Division.TWO.inSentence());
        assertEquals("Division One", Division.TWO.shortLabel());
        assertEquals("National North", Division.NATIONAL_NORTH.shortLabel());
    }

    @Test
    void fixtureIsInADivisionOrACupRound() {
        Fixture league = new Fixture(1, 2027, 1, CompetitionFormat.T20, Division.ONE, 0, 1, 2, false);
        Fixture cup = new Fixture(2, 2027, 1, CompetitionFormat.ONE_DAY, null, 3, 1, 2, false);
        assertFalse(league.isCup());
        assertTrue(cup.isCup());
        assertTrue(cup.involves(1));
        assertTrue(cup.involves(2));
        assertFalse(cup.involves(3));
        assertThrows(IllegalArgumentException.class,
                () -> new Fixture(3, 2027, 1, CompetitionFormat.T20, null, 0, 1, 2, false));
        assertThrows(IllegalArgumentException.class,
                () -> new Fixture(3, 2027, 1, CompetitionFormat.T20, Division.ONE, 1, 1, 2, false));
        assertThrows(IllegalArgumentException.class,
                () -> new Fixture(3, 2027, 1, CompetitionFormat.T20, Division.ONE, 0, 1, 1, false));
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
    void onlyTheNationalLeaguesAreSemiProfessional() {
        for (Division division : Division.of(Category.MEN)) {
            assertEquals(division.tier() < 5, division.professional(), division.label());
        }
        for (Division division : Division.of(Category.WOMEN)) {
            assertEquals(division.tier() < 3, division.professional(), division.label());
        }
    }

    @Test
    void eachPyramidIsItsOwnFromTheTopAndAWomensDivisionStandsWithAMens() {
        assertEquals(List.of(Division.ONE, Division.TWO, Division.THREE, Division.FOUR, Division.NATIONAL_NORTH,
                Division.NATIONAL_SOUTH), Division.of(Category.MEN));
        assertEquals(List.of(Division.WOMEN_PREMIER, Division.WOMEN_CHAMPIONSHIP, Division.WOMEN_NORTH,
                Division.WOMEN_SOUTH), Division.of(Category.WOMEN));
        for (Division division : Division.values()) {
            assertEquals(Category.MEN, division.standing().category(), division.label());
            assertEquals(division.category() == Category.MEN, division.standing() == division, division.label());
        }
        assertEquals(Division.ONE, Division.WOMEN_PREMIER.standing());
        assertEquals("the Women's Premier Division", Division.WOMEN_PREMIER.inSentence());
    }

    @Test
    void recordsKeepWhatTheyAreGiven() {
        Club club = new Club(1, "Kent", "Kent", ClubKind.COUNTY, Region.SOUTH, 1_800_000, 1870, "#800000", "#ffffff");
        assertEquals("Kent", club.name());
        FixtureResult result = new FixtureResult(1, Classification.level(Classification.Status.UNFINISHED, 1, 2),
                List.of(new PlayerPerformance(1, 1, 1, 0, 4, 6, 4, 0, 0, 0, 0, 0, 0)), "Drawn", 4,
                new ScoreSummary(SideScore.NONE, new SideScore(10, 1, 6)));
        assertEquals(1, result.performances().size());
        Player player = new Player("A Name", null, null);
        assertEquals(player, new LeaguePlayer(1, player, 20, "English", false, 60).player());
        assertEquals(500, new Contract(1, 1, 500, 2027, true).annualWage());
    }
}
