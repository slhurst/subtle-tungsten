package org.merrihurst.subtletungsten.league.versus;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SidesTest {

    private static final Fixture MATCH = new Fixture(1, 2000, 1, CricketFormats.ONE_DAY, CountyPyramid.ONE, 0, 7, 9,
            false);
    private static final Fixture RACE = new Fixture(2, 2000, 1, CricketFormats.ONE_DAY, CountyPyramid.ONE, 0,
            List.of(7, 9, 11), false);

    @Test
    void theHomeSideIsNamedFirst() {
        assertEquals(7, Sides.home(MATCH));
        assertEquals(9, Sides.away(MATCH));
    }

    @Test
    void eachSidePlaysTheOther() {
        assertEquals(9, Sides.opponent(MATCH, 7));
        assertEquals(7, Sides.opponent(MATCH, 9));
    }

    @Test
    void aClubNotInTheFixtureHasNoOpponent() {
        assertThrows(IllegalArgumentException.class, () -> Sides.opponent(MATCH, 11));
    }

    @Test
    void aFieldOfMoreThanTwoHasNoHomeSide() {
        assertThrows(IllegalArgumentException.class, () -> Sides.home(RACE));
        assertThrows(IllegalArgumentException.class, () -> Sides.away(RACE));
    }
}
