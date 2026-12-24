package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.engine.TimeOfYear;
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
 * @param season  what the time of year usually brings, or {@code null} for a match outside a career, which has none
 */
record Outlook(String pitch, String weather, String ground, String season) {

    /** How many rating points the selectors must lean one way before it's worth telling the user. */
    private static final double NOTABLE_LEAN = 2;


    static Outlook of(MatchType type, MatchWeather weather, PitchSurface surface) {
        return new Outlook(PitchCondition.preview(surface, type.pitchDays()), WeatherCondition.outlook(weather), null, null);
    }

    /**
     * @return the outlook for a day-night match, or this one if it isn't
     */
    Outlook dayNight(boolean dayNight) {
        return dayNight ? new Outlook(pitch, weather + " " + LightCondition.OUTLOOK, ground, season) : this;
    }

    /**
     * @return the outlook at a ground
     */
    Outlook at(MatchGround ground) {
        return new Outlook(pitch, weather, ground.name() + ", with a boundary of "
                + Math.round(ground.boundary().meanM()) + " m", season);
    }

    /**
     * @return the outlook at a time of year, with whom the selectors lean to for it
     */
    Outlook during(TimeOfYear time) {
        String lean = time.seamLean() >= NOTABLE_LEAN ? " The selectors lean towards seamers."
                : time.seamLean() <= -NOTABLE_LEAN ? " The selectors lean towards spinners." : "";
        return new Outlook(pitch, weather, ground, time.describe() + lean);
    }
}
