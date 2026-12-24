package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.engine.ball.LightCondition;
import org.merrihurst.subtletungsten.engine.ball.PitchCondition;
import org.merrihurst.subtletungsten.engine.ball.WeatherCondition;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;

/**
 * The pitch report and the forecast a side is picked with, in words, so that the user can choose players to suit
 * them, such as an extra seamer for a green pitch under cloud.
 *
 * @param pitch   what sort of pitch it is and what it should offer
 * @param weather the forecast and what it means for the bowlers
 * @param ground  where it's played and how far the rope is, or {@code null} when the page has nothing to say of it
 */
record Outlook(String pitch, String weather, String ground) {

    static Outlook of(MatchType type, MatchWeather weather, PitchSurface surface) {
        return new Outlook(PitchCondition.preview(surface, type.pitchDays()), WeatherCondition.outlook(weather), null);
    }

    /**
     * @return the outlook for a day-night match, or this one if it isn't
     */
    Outlook dayNight(boolean dayNight) {
        return dayNight ? new Outlook(pitch, weather + " " + LightCondition.OUTLOOK, ground) : this;
    }

    /**
     * @return the outlook at a ground
     */
    Outlook at(MatchGround ground) {
        return new Outlook(pitch, weather, ground.name() + ", with a boundary of "
                + Math.round(ground.boundary().meanM()) + " m");
    }
}
