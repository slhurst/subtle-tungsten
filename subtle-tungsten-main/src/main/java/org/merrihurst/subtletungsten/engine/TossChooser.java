package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Team;

/**
 * Decides whether the computer bats or bowls first when it wins the toss, from what a captain can see before it: the
 * sort of pitch, the sky and the forecast.
 */
public final class TossChooser {

    private TossChooser() {
    }

    /**
     * How the side that won the toss reads the pitch's type before a ball is bowled. At its own ground, or at one
     * that's neither side's, it reads it right, as every captain did before grounds had home sides. A visitor can see
     * the grass on a green seamer, but a pitch that will turn, or one that will stay flat, looks at the start much like
     * a balanced one, and only the home side knows how this ground's pitches play, so the visitor takes either for
     * balanced. Nothing is drawn: the doubt is the same every time.
     */
    public static PitchType pitchAsRead(PitchType pitch, MatchGround ground, Team side) {
        boolean visiting = ground.homeTeamId().isPresent() && ground.homeTeamId().getAsLong() != side.id();
        return visiting && pitch != PitchType.GREEN_SEAMER ? PitchType.BALANCED : pitch;
    }

    /**
     * The pitch wears through a match, so batting last is the hardest, and the side batting first gets the best of
     * it. That holds in a T20 too: real captains like to chase in one, but between equal sides without dew the side
     * chasing wins only 48% of decided matches in this engine ({@code DewTossCalibrationTest}), so the computer bats.
     * An overcast first day is worth bowling in.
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
        return true;
    }

    /**
     * As {@link #batsFirst(MatchType, PitchType, MatchWeather)}, for a match that may be a day-night one. In one of
     * those a cloudy first day isn't worth bowling in: the seamers' best hours are the evenings, which come to both
     * sides, and the side batting first won 54% of decided matches even under cloud
     * ({@code DayNightCalibrationTest}). A green seamer is still worth bowling on while it's fresh.
     */
    public static boolean batsFirst(MatchType type, PitchType pitch, MatchWeather weather, boolean dayNight) {
        return dayNight ? pitch != PitchType.GREEN_SEAMER : batsFirst(type, pitch, weather);
    }
}
