package org.merrihurst.subtletungsten.league.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomeTakingsTest {

    private static final Map<CompetitionFormat, Integer> SEASON = Map.of(CricketFormats.T20, 6,
            CricketFormats.ONE_DAY, 5, CricketFormats.FOUR_DAY, 20);

    private static long takings(double popularity, int capacity) {
        Support support = new Support(1_000_000, new Popularity(popularity), CountyPyramid.TWO);
        return HomeTakings.expected(support, TicketPrices.usual(CountyPyramid.TWO, CricketFormats.ALL), capacity,
                Concessions.of(CountyPyramid.TWO, support.popularity(), List.of(), 1900), SEASON);
    }

    @Test
    void aPopularClubIsExpectedToTakeMoreFromTheSameGround() {
        assertTrue(takings(90, 30_000) > 1.8 * takings(65, 30_000));
    }

    @Test
    void aBiggerGroundIsWorthNothingWithoutTheCrowdToFillIt() {
        assertEquals(takings(50, 20_000), takings(50, 40_000));
        assertTrue(takings(90, 4_000) < takings(90, 20_000));
    }

    @Test
    void noHomeDaysTakeNothing() {
        Support support = new Support(1_000_000, Popularity.ORDINARY, CountyPyramid.TWO);
        assertEquals(0, HomeTakings.expected(support, TicketPrices.usual(CountyPyramid.TWO, CricketFormats.ALL), 10_000,
                Concessions.of(support), Map.of()));
    }
}
