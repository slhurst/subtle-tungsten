package org.merrihurst.subtletungsten.model;

import java.util.Objects;

/**
 * The weather for a delivery: what the sky is doing, whether there's dew on the outfield and how the wind blows. {@link #NEUTRAL} is the
 * weather every ball was bowled in before the weather counted, so it changes nothing.
 *
 * @param sky what the sky is doing
 * @param dew whether dew has settled, which makes the ball wet and hard to grip
 * @param light the light it's bowled in, which only matters to a day-night match's pink ball
 * @param wind the wind over the ground
 */
public record Weather(Sky sky, boolean dew, PlayingLight light, Wind wind) {

    /**
     * Some cloud, no dew and no wind, which helps neither bat nor ball.
     */
    public static final Weather NEUTRAL = new Weather(Sky.CLOUDY, false);

    public Weather {
        Objects.requireNonNull(sky, "sky");
        Objects.requireNonNull(light, "light");
        Objects.requireNonNull(wind, "wind");
    }

    /**
     * The weather in a match that isn't a day-night one, without any wind.
     */
    public Weather(Sky sky, boolean dew) {
        this(sky, dew, PlayingLight.ORDINARY, Wind.CALM);
    }

    /**
     * @return this weather, in that light
     */
    public Weather in(PlayingLight light) {
        return new Weather(sky, dew, light, wind);
    }

    /**
     * @return this weather, with that wind
     */
    public Weather withWind(Wind wind) {
        return new Weather(sky, dew, light, wind);
    }

    /**
     * What the sky is doing, which matters to the seamers: the ball swings under cloud cover, and doesn't under clear
     * skies.
     */
    public enum Sky {
        CLEAR("Clear"),
        CLOUDY("Cloudy"),
        OVERCAST("Overcast");

        private final String label;

        Sky(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
