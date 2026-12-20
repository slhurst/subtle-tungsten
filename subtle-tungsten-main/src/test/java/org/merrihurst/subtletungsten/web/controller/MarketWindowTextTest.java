package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MarketWindowTextTest {

    @Test
    void preSeasonWindowIsOpenUntilTheFirstWeek() {
        assertEquals("The pre-season window is open. It shuts when the first week is played",
                MarketController.windowText(0));
    }

    @Test
    void earlyInTheSeasonTheMidSeasonWindowIsNext() {
        assertEquals("The transfer window is shut until the mid-season window opens in week 12. Free agents can be"
                + " signed at any time", MarketController.windowText(5));
    }

    @Test
    void midSeasonWindowSaysWhenItShuts() {
        assertEquals("The mid-season window is open. It shuts after week 13", MarketController.windowText(12));
        assertEquals("The mid-season window is in its last week", MarketController.windowText(13));
    }

    @Test
    void afterTheMidSeasonWindowThePreSeasonIsNext() {
        assertEquals("The mid-season window shut after week 13. The transfer window reopens in the pre-season. Free"
                + " agents can be signed at any time", MarketController.windowText(14));
    }
}
