package org.merrihurst.subtletungsten.model;

import java.util.Objects;

/**
 * The weather for a delivery: what the sky is doing, whether there's dew on the outfield and how the wind blows. {@link #NEUTRAL} is the
 * weather every ball was bowled in before the weather counted, so it changes nothing.
 *
 * @param sky what the sky is doing
 * @param dew whether dew has settled, which makes the ball wet and hard to grip
 * @param wind the wind over the ground
 */
public record Weather(Sky sky, boolean dew, Wind wind) {

    /**
     * Some cloud, no dew and no wind, which helps neither bat nor ball.
     */
    public static final Weather NEUTRAL = new Weather(Sky.CLOUDY, false);

    public Weather {
        Objects.requireNonNull(sky, "sky");
        Objects.requireNonNull(wind, "wind");
    }

    /**
     * Weather without any wind.
     */
    public Weather(Sky sky, boolean dew) {
        this(sky, dew, Wind.CALM);
    }

    public Weather withWind(Wind wind) {
        return new Weather(sky, dew, wind);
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
