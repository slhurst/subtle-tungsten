package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.versus.Sides;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.time.DayOfWeek;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SharedGroundsTest {

    private static Fixture mens(long id, CompetitionFormat format, int home, int away) {
        return new Fixture(id, 2027, 8, format, CountyPyramid.ONE, 0, home, away, false);
    }

    private static Fixture womens(long id, CompetitionFormat format, int home, int away) {
        return new Fixture(id, 2027, 8, format, CountyPyramid.WOMEN_PREMIER, 0, home + 10_000, away + 10_000, false);
    }

    @Test
    void aWomensFixtureMovesToTheOtherGroundWhenItsOwnIsTaken() {
        Fixture women = womens(2, CricketFormats.FOUR_DAY, 1, 2);
        List<Fixture> arranged = SharedGrounds.arranged(List.of(women),
                List.of(mens(1, CricketFormats.FOUR_DAY, 1, 3)));
        assertEquals(10_002, Sides.home(arranged.getFirst()));
        assertEquals(10_001, Sides.away(arranged.getFirst()));
    }

    @Test
    void aWomensFixtureStaysWhenBothGroundsAreTaken() {
        Fixture women = womens(3, CricketFormats.FOUR_DAY, 1, 2);
        List<Fixture> arranged = SharedGrounds.arranged(List.of(women), List.of(
                mens(1, CricketFormats.FOUR_DAY, 1, 3), mens(2, CricketFormats.FOUR_DAY, 2, 4)));
        assertEquals(women, arranged.getFirst());
    }

    @Test
    void twoT20sOnOneEveningAreADoubleHeader() {
        Fixture women = womens(2, CricketFormats.T20, 1, 2);
        assertEquals(List.of(women), SharedGrounds.arranged(List.of(women),
                List.of(mens(1, CricketFormats.T20, 1, 3))));
    }

    @Test
    void theProfessionalWomensFiftyOversAreOnSaturdayAndTheirCupOnTuesday() {
        assertEquals(DayOfWeek.SATURDAY,
                SeasonCalendar.matchDays(womens(1, CricketFormats.ONE_DAY, 1, 2), true).first());
        assertEquals(DayOfWeek.SUNDAY,
                SeasonCalendar.matchDays(mens(1, CricketFormats.ONE_DAY, 1, 2), true).first());
        Fixture cupTie = new Fixture(1, 2027, 3, CricketFormats.ONE_DAY, null, 1, 10_001, 10_002, false);
        assertEquals(DayOfWeek.TUESDAY, SeasonCalendar.matchDays(cupTie, false).first());
        assertEquals(List.of(15), SeasonCalendar.days(cupTie));
    }
}
