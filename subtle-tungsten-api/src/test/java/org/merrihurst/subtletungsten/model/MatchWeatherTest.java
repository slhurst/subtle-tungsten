package org.merrihurst.subtletungsten.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MatchWeatherTest {

    private static final MatchWeather THREE_DAYS = new MatchWeather(
            List.of(Weather.Sky.OVERCAST, Weather.Sky.CLEAR, Weather.Sky.CLOUDY), true);

    @Test
    void eachDayHasItsOwnSky() {
        assertEquals(Weather.Sky.OVERCAST, THREE_DAYS.skyOn(1));
        assertEquals(Weather.Sky.CLEAR, THREE_DAYS.skyOn(2));
        assertEquals(Weather.Sky.CLOUDY, THREE_DAYS.skyOn(3));
    }

    @Test
    void aMatchNotSplitIntoDaysHasTheFirstSky() {
        assertEquals(Weather.Sky.OVERCAST, THREE_DAYS.skyOn(0));
    }

    @Test
    void aDayBeyondTheForecastKeepsTheLastSky() {
        assertEquals(Weather.Sky.CLOUDY, THREE_DAYS.skyOn(4));
    }

    @Test
    void dewOnlyComesOnceItsTime() {
        assertEquals(new Weather(Weather.Sky.OVERCAST, false), THREE_DAYS.at(0, false));
        assertEquals(new Weather(Weather.Sky.OVERCAST, true), THREE_DAYS.at(0, true));
        assertEquals(Weather.NEUTRAL, MatchWeather.NEUTRAL.at(0, true));
    }

    @Test
    void aForecastNeedsASky() {
        assertThrows(IllegalArgumentException.class, () -> new MatchWeather(List.of(), false));
        assertThrows(NullPointerException.class, () -> new MatchWeather(null, false));
        assertThrows(NullPointerException.class, () -> new Weather(null, false));
    }

    @Test
    void theSkiesCantBeChangedAfterwards() {
        List<Weather.Sky> skies = new ArrayList<>(List.of(Weather.Sky.CLEAR));
        MatchWeather weather = new MatchWeather(skies, false);
        skies.set(0, Weather.Sky.OVERCAST);
        assertEquals(Weather.Sky.CLEAR, weather.skyOn(1));
    }

    @Test
    void eachSkyHasALabel() {
        assertEquals("Clear", Weather.Sky.CLEAR.label());
        assertEquals("Cloudy", Weather.Sky.CLOUDY.label());
        assertEquals("Overcast", Weather.Sky.OVERCAST.label());
    }
}
