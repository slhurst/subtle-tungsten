package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.UserMarket;
import org.merrihurst.career.Scouting;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketRefinedTest {

    private static UserMarket.Search search(int maxAge, Map<String, Integer> minimums, Scouting.Interest interest,
                                            long maxWage) {
        return new UserMarket.Search("Smith", "BATTER", maxAge, true, minimums, "AGE", interest, maxWage);
    }

    @Test
    void aSearchByNameRoleOrderAndFreeAgentsUsesNoFinerFilter() {
        assertFalse(MarketController.refined(search(0, Map.of(), null, 0)));
        assertFalse(MarketController.refined(search(0, Map.of("batting", 0), null, 0)), "a least of nothing asks nothing");
    }

    @Test
    void eachFinerFilterOpensThem() {
        assertTrue(MarketController.refined(search(30, Map.of(), null, 0)), "an age");
        assertTrue(MarketController.refined(search(0, Map.of("batting", 50), null, 0)), "a rating");
        assertTrue(MarketController.refined(search(0, Map.of(), Scouting.Interest.KEEN, 0)), "the scouts' impression");
        assertTrue(MarketController.refined(search(0, Map.of(), null, 20_000)), "a wage");
    }
}
