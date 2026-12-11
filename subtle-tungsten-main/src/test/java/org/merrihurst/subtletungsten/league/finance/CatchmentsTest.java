package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubKind;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CatchmentsTest {

    private static Club club(int id, ClubKind kind, int population) {
        return new Club(id, "Club " + id, "C" + id, kind, Region.NORTH, population, 1900, "#000", "#fff");
    }

    private static final Club COUNTY = club(1, ClubKind.COUNTY, 2_000_000);
    private static final Club CITY = club(2, ClubKind.CITY, 600_000);

    @Test
    void successfulCityTakesMoreOfTheCounty() {
        Map<Integer, Integer> level = Catchments.split(COUNTY, List.of(CITY), Map.of());
        Map<Integer, Integer> flying = Catchments.split(COUNTY, List.of(CITY), Map.of(2, new Popularity(90)));
        assertEquals(300_000, level.get(2));
        assertEquals(2_000_000, level.get(1) + level.get(2));
        assertTrue(flying.get(2) > level.get(2));
        assertTrue(flying.get(1) < level.get(1));
    }

    @Test
    void countyKeepsSomeSupportHoweverBigItsCities() {
        Map<Integer, Integer> split = Catchments.split(COUNTY,
                List.of(club(2, ClubKind.CITY, 3_000_000), club(3, ClubKind.CITY, 3_000_000)),
                Map.of(1, new Popularity(0), 2, new Popularity(0)));
        assertTrue(split.get(1) >= 500_000);
        assertTrue(split.get(2) > 0);
    }

    @Test
    void countyWithoutCitiesKeepsEveryone() {
        assertEquals(Map.of(1, 2_000_000), Catchments.split(COUNTY, List.of(), Map.of()));
    }
}
