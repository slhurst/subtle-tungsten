package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OwnFixtureTest {

    private final OwnFixture own = new OwnFixture(7, 1, List.of(
            new OwnFixture.Pick(3, List.of(30, 31), 31),
            new OwnFixture.Pick(5, List.of(50, 51), 50)), null);

    @Test
    void eachClubsSideIsFoundByTheClub() {
        assertEquals(List.of(50, 51), own.pickOf(5).players());
        assertEquals(31, own.pickOf(3).keeper());
    }

    @Test
    void aClubWithNoSideInTheFixtureHasNonePicked() {
        assertThrows(IllegalArgumentException.class, () -> own.pickOf(9));
        assertThrows(IllegalArgumentException.class, () -> OwnFixture.simulated(7).pickOf(3));
    }
}
