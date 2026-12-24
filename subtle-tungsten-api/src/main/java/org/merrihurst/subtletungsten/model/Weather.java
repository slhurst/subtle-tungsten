package org.merrihurst.subtletungsten.model;

import java.util.Objects;

/**
 * The weather for a delivery: what the sky is doing and whether there's dew on the outfield. {@link #NEUTRAL} is the
 * weather every ball was bowled in before the weather counted, so it changes nothing.
 *
 * @param sky what the sky is doing
 * @param dew whether dew has settled, which makes the ball wet and hard to grip
 * @param light the light it's bowled in, which only matters to a day-night match's pink ball
 */
public record Weather(Sky sky, boolean dew, PlayingLight light) {

    /**
     * Some cloud and no dew, which helps neither bat nor ball.
     */
    public static final Weather NEUTRAL = new Weather(Sky.CLOUDY, false);

    public Weather {
        Objects.requireNonNull(sky, "sky");
        Objects.requireNonNull(light, "light");
    }

    /**
     * The weather in a match that isn't a day-night one.
     */
    public Weather(Sky sky, boolean dew) {
        this(sky, dew, PlayingLight.ORDINARY);
    }

    /**
     * @return this weather, in that light
     */
    public Weather in(PlayingLight light) {
        return new Weather(sky, dew, light);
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
