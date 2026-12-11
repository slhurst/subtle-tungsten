package org.merrihurst.subtletungsten.league;

import org.merrihurst.subtletungsten.model.Weather;

import java.util.random.RandomGenerator;

/**
 * Draws the rain that ends a limited-overs fixture early. The engine's {@code RainForecast} only ever delays the start
 * of one, and always leaves enough for a result, but a league also has washouts and matches that can't be finished.
 */
final class LimitedOversRain {
    /**
     * The chance of rain ending play under a cloudy sky, and under an overcast one. A clear day never sees it.
     */
    static final double CLOUDY_RAIN = 0.04;
    static final double OVERCAST_RAIN = 0.15;

    /**
     * How often that rain washes the match out without a ball bowled.
     */
    static final double WASHOUT = 0.3;

    private LimitedOversRain() {
    }

    /**
     * @param oversPerInnings the overs each side has
     * @return how many overs are bowled, counting both inningses, before rain ends play: 0 for a washout, or
     * {@link Integer#MAX_VALUE} if it never does
     */
    static int oversBeforeItEndsPlay(Weather.Sky sky, int oversPerInnings, RandomGenerator random) {
        double chance = switch (sky) {
            case CLEAR -> 0;
            case CLOUDY -> CLOUDY_RAIN;
            case OVERCAST -> OVERCAST_RAIN;
        };
        if (random.nextDouble() >= chance) {
            return Integer.MAX_VALUE;
        }
        return random.nextDouble() < WASHOUT ? 0 : 1 + random.nextInt(2 * oversPerInnings - 1);
    }
}
