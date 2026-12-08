package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

/**
 * Decides whether the computer bats or bowls first when it wins the toss, from what a captain can see before it: the
 * sort of pitch, the sky and the forecast.
 */
public final class TossChooser {

    private TossChooser() {
    }

    /**
     * The pitch wears through a match, so batting last is the hardest, and the side batting first gets the best of
     * it. A T20 is the exception: it's short enough that knowing the target, and so how hard to go, is worth more. An
     * overcast first day is worth bowling in.
     * <p>
     * A green seamer is worth bowling on while it's fresh, whatever the format, and dew will make the ball hard to grip
     * for whoever bowls second. A dustbowl is worth batting on before it turns and a road has little in it for a cloudy
     * sky to help, so on either the sky doesn't matter.
     *
     * @return whether to bat first
     */
    public static boolean batsFirst(MatchType type, PitchType pitch, MatchWeather weather) {
        if (pitch == PitchType.GREEN_SEAMER || weather.dew()) {
            return false;
        }
        if (pitch == PitchType.BALANCED && weather.skyOn(1) == Weather.Sky.OVERCAST) {
            return false;
        }
        return type != MatchType.TWENTY_OVER;
    }
}
