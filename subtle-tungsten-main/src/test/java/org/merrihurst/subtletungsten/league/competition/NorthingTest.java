package org.merrihurst.subtletungsten.league.competition;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubKind;
import org.merrihurst.subtletungsten.model.league.Region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NorthingTest {

    private static Club club(String name, Region region) {
        return new Club(1, name, name, ClubKind.COUNTY, region, 1, 1900, "#000000", "#ffffff");
    }

    @Test
    void northernClubsAreFurtherNorth() {
        assertTrue(Northing.of(club("Northumberland", Region.NORTH)) > Northing.of(club("Yorkshire", Region.NORTH)));
        assertTrue(Northing.of(club("Yorkshire", Region.NORTH)) > Northing.of(club("Warwickshire", Region.NORTH)));
        assertTrue(Northing.of(club("Warwickshire", Region.NORTH)) > Northing.of(club("Cornwall", Region.SOUTH)));
    }

    @Test
    void anUnknownClubIsPlacedByItsRegion() {
        assertTrue(Northing.of(club("Elsewhere", Region.NORTH)) > Northing.of(club("Elsewhere", Region.SOUTH)));
        assertEquals(53.5, Northing.of(club("Elsewhere", Region.NORTH)));
    }
}
