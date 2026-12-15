package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TablesTest {

    @Test
    void thereAreNoPlacesBeforeTheClubHasPlayed() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Division division = career.competition().divisions().get(club);
        assertEquals(List.of(), Tables.byWeek(career, division, club));
    }

    @Test
    void theLastWeeksPlaceIsTheTablesNow() {
        Career career = Worlds.endOfFirstSeason();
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
}
