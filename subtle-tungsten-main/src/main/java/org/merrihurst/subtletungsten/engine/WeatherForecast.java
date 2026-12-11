package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Draws the weather for a match when it's made (see {@link MatchWeather}).
 * <p>
 * As with {@link Form}, the draws must come from their own generator, never the one that decides each ball, so that
 * the weather doesn't change which numbers decide the balls.
 */
public final class WeatherForecast {
    /**
     * The chance of a clear day. It's twice the chance of an overcast one, as clear skies cost the seamers half what
     * cloud cover gives them (see {@code AttributeBasedBallCalculator}), so the two balance out over many matches.
     */
    public static final double CLEAR = 0.4;

    /**
     * The chance of an overcast day. The rest are cloudy, which helps neither side.
     */
    public static final double OVERCAST = 0.2;

    /**
     * The chance that a day of a multi-day match keeps the day before's sky. Weather tends to settle for a few days,
     * and otherwise the day's sky is drawn afresh. Either way each day is as likely to be clear or overcast as the first.
     */
    static final double SETTLED = 0.5;

    private WeatherForecast() {
    }

    /**
     * The chance that dew settles in the evening of a match of this type. A T20 is more often played into the night
     * than a 50-over match, which is often a day game, and a multi-day match isn't played under lights at all.
     */
    static double dewChance(MatchType type) {
        return switch (type) {
            case TWENTY_OVER -> 0.4;
            case FIFTY_OVER -> 0.3;
            case TEST, FOUR_DAY -> 0;
        };
    }

    public static MatchWeather draw(MatchType type, RandomGenerator random) {
        int days = type.isMultiDay() ? type.getDays() : 1;
        List<Weather.Sky> skies = new ArrayList<>(days);
        for (int day = 0; day < days; day++) {
            boolean keep = day > 0 && random.nextDouble() < SETTLED;
            skies.add(keep ? skies.getLast() : sky(random));
        }
        boolean dew = random.nextDouble() < dewChance(type);
        return new MatchWeather(skies, dew);
    }

    private static Weather.Sky sky(RandomGenerator random) {
        double draw = random.nextDouble();
        return draw < CLEAR ? Weather.Sky.CLEAR : draw < CLEAR + OVERCAST ? Weather.Sky.OVERCAST : Weather.Sky.CLOUDY;
    }
}
