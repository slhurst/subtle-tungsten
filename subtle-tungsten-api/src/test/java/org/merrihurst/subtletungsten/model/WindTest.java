package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WindTest {

    @Test
    void aWindBlowsHardestTheWayItIsGoing() {
        Wind wind = new Wind(10, 90);
        assertEquals(10, wind.along(90), 1e-9);
        assertEquals(-10, wind.along(270), 1e-9);
        assertEquals(0, wind.along(0), 1e-9);
    }

    @Test
    void aCalmBlowsNowhere() {
        assertTrue(Wind.CALM.calm());
        assertEquals(0, Wind.CALM.along(45));
        assertEquals(Wind.CALM, new Wind(0, 200), "a calm has no direction to tell it from another");
    }

    @Test
    void directionsGoRoundTheCompass() {
        assertEquals(new Wind(5, 350), new Wind(5, -10));
        assertThrows(IllegalArgumentException.class, () -> new Wind(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Wind(Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new Wind(Wind.MOST_MPH + 1, 0));
    }
}
