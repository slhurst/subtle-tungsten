package org.merrihurst.career.finance;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;

import java.time.DayOfWeek;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class AttendanceModelTest {

    private static final Support HOME = new Support(1_000_000, Popularity.ORDINARY, CountyPyramid.ONE);
    private static final Support AWAY = new Support(500_000, Popularity.ORDINARY, CountyPyramid.ONE);

    private static MatchDay t20() {
        return MatchDay.of(CricketFormats.T20, HOME, AWAY, 25, 30_000);
    }

    private static double demand(MatchDay match) {
        return AttendanceModel.expectedDemand(match);
    }

    @Test
    void shortFormatsDrawTheMost() {
        double t20 = demand(t20());
        double oneDay = demand(MatchDay.of(CricketFormats.ONE_DAY, HOME, AWAY, 25, 30_000)
                .withDay(DayOfWeek.FRIDAY, false));
        double fourDay = demand(MatchDay.of(CricketFormats.FOUR_DAY, HOME, AWAY, 19, 30_000)
                .withDay(DayOfWeek.FRIDAY, false));
        assertTrue(t20 > oneDay && oneDay > fourDay);
    }

    @Test
    void deadLastDayDrawsFewer() {
        MatchDay day = MatchDay.of(CricketFormats.FOUR_DAY, HOME, AWAY, 19, 30_000);
        assertEquals(demand(day), demand(day.asLastDay(true)), 0.001);
        assertTrue(demand(day.asLastDay(false)) < demand(day.asLastDay(true)));
    }

    @Test
    void aFourDayMatchsCrowdThinsAsItWearsOn() {
        MatchDay day = MatchDay.of(CricketFormats.FOUR_DAY, HOME, AWAY, 19, 30_000);
        double total = 0;
        for (int d = 0; d < 4; d++) {
            total += demand(day.withDayOfMatch(d));
            if (d > 0) {
                assertTrue(demand(day.withDayOfMatch(d)) < demand(day.withDayOfMatch(d - 1)), "day " + (d + 1));
            }
        }
        assertEquals(4 * demand(day) / AttendanceModel.FOUR_DAY_PROFILE[0], total, 0.001,
                "over four days it draws as many as four ordinary days");
        assertTrue(demand(day.withDay(DayOfWeek.SATURDAY, false)) > demand(day), "a weekend day draws more");
        assertEquals(demand(day.withDayOfMatch(3)), demand(day.withDayOfMatch(7)), 0.001);
    }

    @Test
    void aMatchOverEarlyEndsOnItsOwnLastDay() {
        MatchDay second = MatchDay.of(CricketFormats.FOUR_DAY, HOME, AWAY, 19, 30_000).withDayOfMatch(1);
        assertEquals(demand(second), demand(second.asLastDay(true)), 0.001, "a result on the second day");
        assertEquals(demand(second) * AttendanceModel.DEAD_LAST_DAY, demand(second.asLastDay(false)), 0.001);
        assertThrows(IllegalArgumentException.class, () -> second.withDayOfMatch(-1));
    }

    @Test
    void derbiesHolidaysCupTiesAndLightsRaiseTheCrowd() {
        double plain = demand(t20());
        assertTrue(demand(t20().withRivalry(8)) > plain);
        assertTrue(demand(t20().withDay(DayOfWeek.FRIDAY, true)) > plain);
        assertTrue(demand(t20().asCupTie(false)) > plain);
        assertTrue(demand(t20().withFloodlights(true)) > plain);
        MatchDay fourDay = MatchDay.of(CricketFormats.FOUR_DAY, HOME, AWAY, 19, 30_000);
        assertTrue(demand(fourDay.withFloodlights(true)) > demand(fourDay) * 1.2, "people come after work");
    }

    @Test
    void badWeatherAndHighPricesKeepPeopleAway() {
        double plain = demand(t20());
        assertTrue(demand(t20().withWeather(Sky.CLEAR, 0, false)) > plain);
        assertTrue(demand(t20().withWeather(Sky.OVERCAST, 0, false)) < plain);
        assertTrue(demand(t20().withWeather(Sky.CLOUDY, 0.5, false)) < plain);
        assertTrue(demand(t20().withTicketPrice(40)) < plain);
        assertTrue(demand(t20().withTicketPrice(15)) > plain);
    }

    @Test
    void washoutTakesTheGateButDrawsAsUsual() {
        Random random = new Random(1);
        Random other = new Random(1);
        assertEquals(0, AttendanceModel.attendance(t20().withWeather(Sky.OVERCAST, 1, true), random).crowd());
        AttendanceModel.attendance(t20(), other);
        assertEquals(other.nextLong(), random.nextLong());
    }

    @Test
    void crowdIsCappedAtTheGround() {
        Attendance small = AttendanceModel.attendance(MatchDay.of(CricketFormats.T20, HOME, AWAY, 25, 100),
                new Random(1));
        assertEquals(100, small.crowd());
        assertTrue(small.soldOut());
        assertEquals(1, small.fill());
        Attendance none = new Attendance(0, 0, 0);
        assertEquals(0, none.fill());
    }

    @Test
    void villageDrawnAgainstTheTopTierPacksItsGreen() {
        Support village = new Support(3_000, Popularity.ORDINARY, null);
        MatchDay big = MatchDay.of(CricketFormats.ONE_DAY, village, HOME, 6, 100_000).asCupTie(false);
        MatchDay local = MatchDay.of(CricketFormats.ONE_DAY, village, village, 6, 100_000).asCupTie(false);
        assertTrue(demand(big) > 3 * demand(local));
    }

    @Test
    void neutralGroundDrawsFromBothSidesAtTheHigherPrice() {
        Support lower = new Support(1_000_000, Popularity.ORDINARY, CountyPyramid.FOUR);
        MatchDay fin = MatchDay.of(CricketFormats.ONE_DAY, lower, HOME, 25, 100_000).asCupTie(true);
        assertEquals(25, AttendanceModel.fairPrice(fin));
        MatchDay other = MatchDay.of(CricketFormats.ONE_DAY, HOME, lower, 25, 100_000).asCupTie(true);
        assertEquals(demand(fin), demand(other), 0.001);
    }

    @Test
    void membershipsFollowTheSupport() {
        Support village = new Support(3_000, Popularity.ORDINARY, null);
        assertTrue(AttendanceModel.members(HOME) > AttendanceModel.members(village));
        assertEquals(150, AttendanceModel.membershipPrice(HOME));
        assertEquals(36, AttendanceModel.membershipPrice(village));
    }

    @Test
    void theDearerTheTicketTheFewerOfThoseInterestedPay() {
        double last = 1;
        for (long price : new long[]{1, 10, 25, 40, 75}) {
            double chance = AttendanceModel.buyingChance(price, 25);
            assertTrue(chance < last && chance > 0, "at " + price);
            last = chance;
        }
        assertEquals(AttendanceModel.BUY_AT_GOING_PRICE, AttendanceModel.buyingChance(25, 25), 1e-9);
    }

    @Test
    void theBestPriceIsTheGoingOneWithSeatsToSpareAndDearerWithoutThem() {
        assertEquals(25, AttendanceModel.bestPrice(t20(), 0, 13, 75), 1);
        MatchDay small = MatchDay.of(CricketFormats.T20, HOME, AWAY, 25, 5_000);
        long best = AttendanceModel.bestPrice(small, 0, 13, 75);
        assertTrue(best > 30, "a small ground charges more: " + best);
        assertTrue(AttendanceModel.sellOutChance(small) > 0.9);
        assertEquals(0, AttendanceModel.sellOutChance(t20()));
        assertEquals(0, AttendanceModel.sellOutChance(MatchDay.of(CricketFormats.T20, HOME, AWAY, 25, 0)));
    }
}
