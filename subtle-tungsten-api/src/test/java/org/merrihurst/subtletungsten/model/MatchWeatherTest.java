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

    @Test
    void eachDayHasItsOwnWind() {
        Wind first = new Wind(10, 90);
        Wind second = new Wind(14, 110);
        MatchWeather windy = THREE_DAYS.withWinds(List.of(first, second));

        assertEquals(first, windy.at(0, false).wind());
        assertEquals(first, windy.windOn(1));
        assertEquals(second, windy.windOn(2));
        assertEquals(second, windy.windOn(3), "a day beyond the forecast keeps the last wind");
        assertEquals(first, windy.windAfter(89, 90));
        assertEquals(second, windy.windAfter(90, 90));
        assertEquals(windy.winds(), windy.withStoppages(List.of()).winds());
        assertEquals(2, new MatchWeather(List.of(Weather.Sky.CLEAR), false, List.of(), 2).withWinds(windy.winds())
                .withStoppages(List.of()).badLight(), "neither loses the light to expect");
        assertEquals(Wind.CALM, THREE_DAYS.windOn(2));
        assertEquals(THREE_DAYS, THREE_DAYS.withWinds(List.of(Wind.CALM, Wind.CALM)), "calm days are no wind at all");
    }

    @Test
    void anOverWasBowledInTheWindOfItsDay() {
        Wind first = new Wind(10, 90);
        Wind second = new Wind(14, 110);
        Match match = new Match(1, com.google.common.collect.ImmutableList.of(), null, null, MatchType.TEST, null,
                THREE_DAYS.withWinds(List.of(first, second)));

        assertEquals(first, match.windFor(0, MatchType.TEST.getOversPerDay() - 1));
        assertEquals(second, match.windFor(0, MatchType.TEST.getOversPerDay()));
    }
}
