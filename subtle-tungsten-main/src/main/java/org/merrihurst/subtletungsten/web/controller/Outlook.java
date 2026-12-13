package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.engine.ball.PitchCondition;
import org.merrihurst.subtletungsten.engine.ball.WeatherCondition;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;

/**
 * The pitch report and the forecast a side is picked with, in words, so that the user can choose players to suit
 * them, such as an extra seamer for a green pitch under cloud.
 *
 * @param pitch   what sort of pitch it is and what it should offer
 * @param weather the forecast and what it means for the bowlers
 */
record Outlook(String pitch, String weather) {

    static Outlook of(MatchType type, MatchWeather weather, PitchSurface surface) {
        return new Outlook(PitchCondition.preview(surface, type.pitchDays()), WeatherCondition.outlook(weather));
    }
}
