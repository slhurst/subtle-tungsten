package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The weather in words. Like {@link BallCondition}, it lives beside {@link AttributeBasedBallCalculator}, so what the
 * user is told can't drift from what the weather does.
 *
 * @param name   e.g. {@code "Overcast"}, or {@code "Dew"} once it has settled, as it then matters most
 * @param detail what it's doing to the bowlers, in sentences
 */
public record WeatherCondition(String name, String detail) {

    /**
     * @param weather   the weather for the next delivery
     * @param dewToCome whether dew is expected later in the match, to warn of before it comes
     */
    public static WeatherCondition of(Weather weather, boolean dewToCome) {
        String detail = switch (weather.sky()) {
            case CLEAR -> "Clear skies: the ball isn't swinging, so the seamers are a little easier to face.";
            case CLOUDY -> "Some cloud: nothing much in the air for bat or ball.";
            case OVERCAST -> "Cloud cover: the ball is swinging, so the seamers are harder to face.";
        };
        if (weather.dew()) {
            detail += " Dew has made the ball wet and hard to grip, so the bowlers, the spinners most, are easier to score"
                    + " off.";
        } else if (dewToCome) {
            detail += " Dew is expected under the lights in the second innings.";
        }
        return new WeatherCondition(weather.dew() ? "Dew" : weather.sky().label(), detail);
    }

    /**
     * The weather for the whole match, for the toss, as captains look at the forecast before choosing to bat or bowl.
     *
     * @return e.g. {@code "Forecast: day 1 overcast, day 2 clear."} or {@code "Forecast: cloudy, with dew under the
     * lights in the second innings."}
     */
    public static String forecast(MatchWeather weather) {
        List<Weather.Sky> skies = weather.skies();
        String sky;
        if (skies.size() == 1) {
            sky = lowerCase(skies.getFirst());
        } else {
            List<String> days = new ArrayList<>();
            for (int day = 0; day < skies.size(); day++) {
                days.add("day " + (day + 1) + " " + lowerCase(skies.get(day)));
            }
            sky = String.join(", ", days);
        }
        return "Forecast: " + sky + (weather.dew() ? ", with dew under the lights in the second innings" : "") + ".";
    }

    private static String lowerCase(Weather.Sky sky) {
        return sky.label().toLowerCase(Locale.ROOT);
    }
}
