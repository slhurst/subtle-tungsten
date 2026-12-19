package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.finance.HostedDay;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TakingsTest {

    private static HostedDay day(int crowd) {
        return new HostedDay(crowd, 10, false, CricketFormats.FOUR_DAY, null);
    }

    @Test
    void aFixturesHomeDaysAreFoundFromItsFirst() {
        Takings takings = new Takings();
        takings.host(7, day(100));
        takings.host(7, day(200));
        takings.host(9, day(300));
        assertEquals(OptionalInt.of(0), takings.firstDay(7));
        assertEquals(OptionalInt.of(2), takings.firstDay(9));
        assertEquals(OptionalInt.empty(), takings.firstDay(8));
        assertEquals(300, takings.hostedDays().get(2).crowd());
    }
}
