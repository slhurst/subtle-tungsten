package org.merrihurst.subtletungsten.league.commerce;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TicketLimitsTest {

    @Test
    void aTicketIsNeverFree() {
        assertEquals(1, TicketLimits.cheapest(1));
        assertEquals(1, TicketLimits.cheapest(0));
    }

    @Test
    void theLimitsAreHalfAndThreeTimesTheUsualPrice() {
        assertEquals(10, TicketLimits.cheapest(20));
        assertEquals(60, TicketLimits.dearest(20));
    }
}
