package org.merrihurst.subtletungsten.model.league;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixtureTest {

    private static Fixture race(List<Integer> entrants) {
        return new Fixture(1, 2000, 1, CompetitionFormat.T20, PyramidTest.LADDER.divisions().getFirst(), 0, entrants, false);
    }

    @Test
    void aFieldOfAnySizeCanBeEntered() {
        Fixture race = race(List.of(3, 5, 7, 9));
        assertTrue(race.involves(7));
        assertFalse(race.involves(4));
    }

    @Test
    void anEventNeedsAtLeastTwoEntrants() {
        assertThrows(IllegalArgumentException.class, () -> race(List.of(3)));
        assertThrows(IllegalArgumentException.class, () -> race(List.of()));
    }

    @Test
    void nobodyIsEnteredTwice() {
        assertThrows(IllegalArgumentException.class, () -> race(List.of(3, 5, 3)));
    }

    @Test
    void theEntrantsAreFixedWhenTheFixtureIsMade() {
        List<Integer> entrants = new ArrayList<>(List.of(3, 5));
        Fixture fixture = race(entrants);
        entrants.add(7);
        assertEquals(List.of(3, 5), fixture.entrants());
        assertThrows(UnsupportedOperationException.class, () -> fixture.entrants().add(9));
    }

    @Test
    void twoClubsAreEnteredInTheOrderNamed() {
        assertEquals(List.of(5, 3), new Fixture(1, 2000, 1, CompetitionFormat.T20, PyramidTest.LADDER.divisions().getFirst(), 0, 5, 3, false)
                .entrants());
    }

    @Test
    void aClubPlaysEveryOtherEntrant() {
        Fixture race = race(List.of(3, 1, 2));
        assertEquals(List.of(3, 2), race.opponents(1));
        assertEquals(List.of(1, 2), race.opponents(3));
        assertThrows(IllegalArgumentException.class, () -> race.opponents(4));
    }
}
