package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class WeatherForecastTest {

    private static final int MATCHES = 20_000;

    @Test
    void aTestHasASkyForEachDay() {
        assertEquals(MatchType.TEST.getDays(),
                WeatherForecast.draw(MatchType.TEST, new SplittableRandom(1)).skies().size());
    }

    @Test
    void aLimitedOversMatchHasOneSky() {
        assertEquals(1, WeatherForecast.draw(MatchType.TWENTY_OVER, new SplittableRandom(1)).skies().size());
        assertEquals(1, WeatherForecast.draw(MatchType.FIFTY_OVER, new SplittableRandom(1)).skies().size());
    }

    @Test
    void theSameSeedDrawsTheSameWeather() {
        assertEquals(WeatherForecast.draw(MatchType.TEST, new SplittableRandom(5)),
                WeatherForecast.draw(MatchType.TEST, new SplittableRandom(5)));
    }

    @Test
    void aTestIsNeverPlayedInDew() {
        SplittableRandom random = new SplittableRandom(2);
        for (int i = 0; i < 1_000; i++) {
            assertFalse(WeatherForecast.draw(MatchType.TEST, random).dew());
        }
    }

    @Test
    void dewComesMoreOftenInAT20ThanA50OverMatch() {
        assertEquals(WeatherForecast.dewChance(MatchType.TWENTY_OVER), dewShare(MatchType.TWENTY_OVER), 0.02);
        assertEquals(WeatherForecast.dewChance(MatchType.FIFTY_OVER), dewShare(MatchType.FIFTY_OVER), 0.02);
        assertTrue(WeatherForecast.dewChance(MatchType.TWENTY_OVER) > WeatherForecast.dewChance(MatchType.FIFTY_OVER));
    }

    private static double dewShare(MatchType type) {
        SplittableRandom random = new SplittableRandom(3);
        int dewy = 0;
        for (int i = 0; i < MATCHES; i++) {
            if (WeatherForecast.draw(type, random).dew()) {
                dewy++;
            }
        }
        return (double) dewy / MATCHES;
    }

    @Test
    void everyDayIsAsLikelyToBeClearOrOvercastAsTheFirst() {
        SplittableRandom random = new SplittableRandom(4);
        int days = MatchType.TEST.getDays();
        Map<Weather.Sky, Integer> first = new EnumMap<>(Weather.Sky.class);
        Map<Weather.Sky, Integer> last = new EnumMap<>(Weather.Sky.class);
        for (int i = 0; i < MATCHES; i++) {
            MatchWeather weather = WeatherForecast.draw(MatchType.TEST, random);
            first.merge(weather.skyOn(1), 1, Integer::sum);
            last.merge(weather.skyOn(days), 1, Integer::sum);
        }
        for (Map<Weather.Sky, Integer> counts : List.of(first, last)) {
            assertEquals(WeatherForecast.CLEAR, counts.get(Weather.Sky.CLEAR) / (double) MATCHES, 0.02);
            assertEquals(WeatherForecast.OVERCAST, counts.get(Weather.Sky.OVERCAST) / (double) MATCHES, 0.02);
        }
    }

    @Test
    void theWeatherTendsToSettle() {
        SplittableRandom random = new SplittableRandom(6);
        int same = 0;
        for (int i = 0; i < MATCHES; i++) {
            MatchWeather weather = WeatherForecast.draw(MatchType.TEST, random);
            if (weather.skyOn(1) == weather.skyOn(2)) {
                same++;
            }
        }
        // Kept half the time, and otherwise drawn afresh, which gives the same sky by chance some of the time too
        double chance = WeatherForecast.CLEAR * WeatherForecast.CLEAR + WeatherForecast.OVERCAST * WeatherForecast.OVERCAST
                + Math.pow(1 - WeatherForecast.CLEAR - WeatherForecast.OVERCAST, 2);
        assertEquals(WeatherForecast.SETTLED + (1 - WeatherForecast.SETTLED) * chance, same / (double) MATCHES, 0.02);
    }
}
