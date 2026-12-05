package org.merrihurst.subtletungsten.model;

import java.util.Objects;

/**
 * The weather for a delivery: what the sky is doing and whether there's dew on the outfield. {@link #NEUTRAL} is the
 * weather every ball was bowled in before the weather counted, so it changes nothing.
 *
 * @param sky what the sky is doing
 * @param dew whether dew has settled, which makes the ball wet and hard to grip
 */
public record Weather(Sky sky, boolean dew) {

    /**
     * Some cloud and no dew, which helps neither bat nor ball.
     */
    public static final Weather NEUTRAL = new Weather(Sky.CLOUDY, false);

    public Weather {
        Objects.requireNonNull(sky, "sky");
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
