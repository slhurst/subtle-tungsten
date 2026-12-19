package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.squad.SquadFixtures;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AvailabilityTest {

    @Test
    void professionalsAreAlwaysFreeAndPartTimersMostly() {
        Random random = new Random(1);
        for (CompetitionFormat format : CricketFormats.ALL) {
            var fixture = SquadFixtures.fixture(format);
            assertTrue(Availability.free(true, fixture, random));
            long free = IntStream.range(0, 1000).filter(_ -> Availability.free(false, fixture, random)).count();
            assertTrue(free > 700 && free < 990, format + " " + free);
        }
        assertEquals(0.7, Availability.chanceFree(SquadFixtures.cupTie(1)));
    }
}
