package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.competition.PointsDeduction;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.motorsport.Careers;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TablesTest {

    @Test
    void thereAreNoPlacesBeforeTheClubHasPlayed() {
        Career career = Careers.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        assertEquals(List.of(), Tables.byWeek(career, division, club));
    }

    @Test
    void theLastWeeksPlaceIsTheTablesNow() {
        Career career = Careers.endOfFirstSeason();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        List<Tables.WeekPosition> places = Tables.byWeek(career, division, club);
        assertTrue(places.size() > 1);
        assertEquals(Tables.of(career, division).standingOf(club).position(), places.getLast().position());
        assertEquals(Tables.of(career, division).standingOf(club).points(), places.getLast().points());
        for (int i = 1; i < places.size(); i++) {
            assertEquals(places.get(i - 1).week() + 1, places.get(i).week());
        }
    }

    @Test
    void aSportOfOneFormatHasNoFormatTablesNorTheirPrizes() {
        Career career = Careers.endOfFirstSeason();
        Division division = career.competition().divisions().get(career.userClub().orElseThrow());
        assertEquals(List.of(), Tables.formats(career, division));
        assertEquals(java.util.Map.of(), Tables.formatWinners(career, List.of(division)));
    }

    @Test
    void aDeductionCountsFromTheFirstWeek() {
        Career career = Careers.endOfFirstSeason();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        List<SeasonDeduction> deductions = new ArrayList<>(career.competition().deductions());
        deductions.add(new SeasonDeduction(career.season(), new PointsDeduction(club, 3, "For the test")));
        Career docked = career.withCompetition(career.competition().withDeductions(deductions));

        assertEquals(Tables.byWeek(career, division, club).getFirst().points() - 3,
                Tables.byWeek(docked, division, club).getFirst().points());
    }
}
