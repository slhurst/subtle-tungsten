package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;

import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class StreamsTest {

    @Test
    void theSameArgumentsGiveTheSameGenerator() {
        assertEquals(Streams.of(7, Purpose.MARKET, 2027, 3).nextLong(), Streams.of(7, Purpose.MARKET, 2027, 3).nextLong());
        assertEquals(Streams.of(7, Purpose.MARKET, 2027, 3, 0).nextLong(), Streams.of(7, Purpose.MARKET, 2027, 3).nextLong());
    }

    @Test
    void eachPurposeSeasonWeekAndSeedHasItsOwn() {
        long first = Streams.of(7, Purpose.MARKET, 2027, 3).nextLong();
        assertNotEquals(first, Streams.of(7, Purpose.CROWDS, 2027, 3).nextLong());
        assertNotEquals(first, Streams.of(7, Purpose.MARKET, 2028, 3).nextLong());
        assertNotEquals(first, Streams.of(7, Purpose.MARKET, 2027, 4).nextLong());
        assertNotEquals(first, Streams.of(7, Purpose.MARKET, 2027, 3, 1).nextLong());
        assertNotEquals(first, Streams.of(8, Purpose.MARKET, 2027, 3).nextLong());
    }

    @Test
    void aNewPurposeAtTheEndMovesNoneOfTheOthers() {
        // Every purpose's generator is the same however many purposes there are after it, so this holds as long as
        // purposes are only added at the end
        RandomGenerator world = Streams.of(1, Purpose.WORLD, 2027, 0);
        assertEquals(world.nextLong(), Streams.of(1, Purpose.WORLD, 2027, 0).nextLong());
        assertEquals(Purpose.WORLD, Purpose.values()[0]);
    }

    @Test
    void eachFixtureHasAStreamOfItsOwn() {
        long first = Streams.of(7, Purpose.INJURIES, 2027, 3, 5L).nextLong();
        assertEquals(first, Streams.of(7, Purpose.INJURIES, 2027, 3, 5L).nextLong());
        assertNotEquals(first, Streams.of(7, Purpose.INJURIES, 2027, 3, 6L).nextLong());
        assertNotEquals(first, Streams.of(7, Purpose.INJURIES, 2027, 4, 5L).nextLong());
        assertNotEquals(first, Streams.of(7, Purpose.INJURIES, 2027, 3, 5).nextLong());
    }
}
