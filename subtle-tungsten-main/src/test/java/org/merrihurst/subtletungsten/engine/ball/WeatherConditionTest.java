package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WeatherConditionTest {

    @Test
    void eachSkyIsNamedAndSaysWhatItDoesForTheSeamers() {
        WeatherCondition clear = WeatherCondition.of(new Weather(Weather.Sky.CLEAR, false), false);
        WeatherCondition cloudy = WeatherCondition.of(Weather.NEUTRAL, false);
        WeatherCondition overcast = WeatherCondition.of(new Weather(Weather.Sky.OVERCAST, false), false);
        assertEquals("Clear", clear.name());
        assertEquals("Clear skies: the ball isn't swinging, so the seamers are a little easier to face.",
                clear.detail());
        assertEquals("Cloudy", cloudy.name());
        assertEquals("Some cloud: nothing much in the air for bat or ball.", cloudy.detail());
        assertEquals("Overcast", overcast.name());
        assertEquals("Cloud cover: the ball is swinging, so the seamers are harder to face.", overcast.detail());
    }

    @Test
    void theWordsFollowWhatTheCalculatorGivesSeamers() {
        for (Weather.Sky sky : Weather.Sky.values()) {
            double rating = AttributeBasedBallCalculator.weatherRating(BowlingStyle.FAST, new Weather(sky, false));
            String detail = WeatherCondition.of(new Weather(sky, false), false).detail();
            assertEquals(rating > 0, detail.contains("harder"), sky.label());
            assertEquals(rating < 0, detail.contains("easier"), sky.label());
        }
    }

    @Test
    void dewIsNamedOnceItHasSettled() {
        WeatherCondition dew = WeatherCondition.of(new Weather(Weather.Sky.OVERCAST, true), false);
        assertEquals("Dew", dew.name());
        assertTrue(dew.detail().startsWith("Cloud cover"), "the sky still counts");
        assertTrue(dew.detail().endsWith(" Dew has made the ball wet and hard to grip, so the bowlers, the spinners"
                + " most, are easier to score off."));
    }

    @Test
    void dewToComeIsForecast() {
        WeatherCondition before = WeatherCondition.of(Weather.NEUTRAL, true);
        assertEquals("Cloudy", before.name());
        assertTrue(before.detail().endsWith(" Dew is expected under the lights in the second innings."));
    }

    @Test
    void theForecastForADayGivesTheSkyAndAnyDew() {
        assertEquals("Forecast: cloudy.", WeatherCondition.forecast(MatchWeather.NEUTRAL));
        assertEquals("Forecast: clear, with dew under the lights in the second innings.",
                WeatherCondition.forecast(new MatchWeather(List.of(Weather.Sky.CLEAR), true)));
    }

    @Test
    void theForecastForAMultiDayMatchGivesEachDay() {
        assertEquals("Forecast: day 1 overcast, day 2 clear, day 3 cloudy.", WeatherCondition.forecast(
                new MatchWeather(List.of(Weather.Sky.OVERCAST, Weather.Sky.CLEAR, Weather.Sky.CLOUDY), false)));
    }

    @Test
    void theOutlookSaysWhatTheSkiesMeanForTheSeamers() {
        assertEquals("Forecast: overcast. Cloud cover should help the ball swing, which suits the seamers.",
                WeatherCondition.outlook(new MatchWeather(List.of(Weather.Sky.OVERCAST), false)));
        assertEquals("Forecast: day 1 overcast, day 2 clear. Cloud cover on the overcast days should help the ball"
                        + " swing, which suits the seamers.",
                WeatherCondition.outlook(new MatchWeather(List.of(Weather.Sky.OVERCAST, Weather.Sky.CLEAR), false)));
        assertEquals("Forecast: clear. Clear skies mean little swing, so the seamers will have to work for their"
                + " wickets.", WeatherCondition.outlook(new MatchWeather(List.of(Weather.Sky.CLEAR), false)));
        assertEquals("Forecast: cloudy.", WeatherCondition.outlook(MatchWeather.NEUTRAL));
    }

    @Test
    void theOutlookWarnsOfDew() {
        assertTrue(WeatherCondition.outlook(new MatchWeather(List.of(Weather.Sky.CLOUDY), true))
                .endsWith(" Dew will make the ball hard to grip for the side bowling second, the spinners most."));
    }
}
