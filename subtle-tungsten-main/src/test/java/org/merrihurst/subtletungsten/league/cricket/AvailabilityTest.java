package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.squad.SquadFixtures;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;

import java.util.function.IntPredicate;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AvailabilityTest {

    private static final int DRAWS = 20_000;

    private static Fixture fixture(long id, CompetitionFormat format) {
        return new Fixture(id, 2030, 5, format, CountyPyramid.NATIONAL_NORTH, 0, 1, 2, false);
    }

    private static double share(IntPredicate free) {
        return IntStream.range(0, DRAWS).filter(free).count() / (double) DRAWS;
    }

    @Test
    void professionalsAreAlwaysFreeAndPartTimersAsOftenAsTheFormatAllows() {
        for (CompetitionFormat format : CricketFormats.ALL) {
            Fixture one = fixture(40, format);
            double chance = Availability.chanceFree(one);
            assertTrue(IntStream.range(0, 1000).allMatch(id -> Availability.free(1, one, id, true)));
            assertEquals(chance, share(id -> Availability.free(1, one, id, false)), 0.012, format + " by player");
            assertEquals(chance, share(id -> Availability.free(1, fixture(id, format), 7, false)), 0.012,
                    format + " by fixture");
            assertEquals(chance, share(seed -> Availability.free(seed, one, 7, false)), 0.012, format + " by career");
        }
        assertEquals(0.7, Availability.chanceFree(SquadFixtures.cupTie(1)));
    }

    @Test
    void onePlayersDayOrFixtureSaysNothingOfTheNext() {
        CompetitionFormat format = CricketFormats.FOUR_DAY;
        Fixture one = fixture(40, format);
        double both = Math.pow(Availability.chanceFree(one), 2);
        assertEquals(both, share(id -> Availability.free(1, one, id, false)
                && Availability.free(1, one, id + 1, false)), 0.014, "nearby players");
        assertEquals(both, share(id -> Availability.free(1, fixture(id, format), 7, false)
                && Availability.free(1, fixture(id + 1, format), 7, false)), 0.014, "nearby fixtures");
        assertEquals(both, share(id -> Availability.free(1, fixture(id, format), 7, false)
                && Availability.free(1, fixture(id + 1, format), 6, false)), 0.014, "one up and the other down");
    }
}
