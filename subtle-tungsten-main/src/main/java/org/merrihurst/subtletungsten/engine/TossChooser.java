package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;

/**
 * Decides whether the computer bats or bowls first when it wins the toss. Unlike
 * {@link BasedOnPreviousSpellBowlerChooser}, it's shown the pitch, because captains inspect it before the toss and it
 * hasn't been played on yet.
 */
public final class TossChooser {

    /**
     * Seam movement from which the pitch is green enough to bowl on first, whatever the format. Bowling on it while
     * it's fresh is then worth more than avoiding batting last on it once it's worn.
     */
    static final int GREEN_SEAM = 75;

    private TossChooser() {
    }

    /**
     * The pitch wears through a match, so batting last is the hardest, and the side batting first gets the best of
     * it. A T20 is the exception: it's short enough that knowing the target, and so how hard to go, is worth more.
     * Either way a green pitch is worth bowling on first.
     *
     * @param pitch the pitch before a ball has been bowled
     * @return whether to bat first
     */
    public static boolean batsFirst(MatchType type, PitchAttributes pitch) {
        return batsFirst(type, pitch, MatchWeather.NEUTRAL);
    }

    /**
     * As for {@link #batsFirst(MatchType, PitchAttributes)}, but the captain also looks at the sky and the forecast:
     * an overcast first day is worth bowling in, and so is a match where dew will make the ball hard to grip for
     * whoever bowls second.
     */
    public static boolean batsFirst(MatchType type, PitchAttributes pitch, MatchWeather weather) {
        if (pitch.seamMovement() >= GREEN_SEAM || weather.skyOn(1) == Weather.Sky.OVERCAST || weather.dew()) {
            return false;
        }
        return type != MatchType.TWENTY_OVER;
    }
}
