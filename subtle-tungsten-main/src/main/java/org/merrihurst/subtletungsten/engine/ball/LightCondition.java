package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.DayNight;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.PlayingLight;

/**
 * A day-night match in words. Like {@link BallCondition}, it lives beside the {@link PinkBall} it describes.
 */
public final class LightCondition {

    /** What a day-night match is, for wherever a fixture or its forecast is shown. */
    public static final String OUTLOOK = "It's a day-night match with a pink ball: play starts in the afternoon and ends"
            + " under floodlights, when the seamers, most of all with a new ball, are at their most dangerous. The ball"
            + " seldom reverses and grips a little less for the spinners. Bad light won't stop play, and"
            + " dew never settles in a match of more than a day.";

    private LightCondition() {
    }

    /**
     * @return what the light is doing for the next over, in sentences with a space before them, or an empty string in a
     * match that isn't a day-night one
     */
    public static String of(Match match) {
        if (!match.dayNight()) {
            return "";
        }
        PlayingLight light = match.weatherNow().light();
        return switch (light) {
            case AFTERNOON -> {
                int perDay = match.type().getOversPerDay();
                int until = new DayNight(match.oversElapsed(), perDay, match.weather().stoppages())
                        .oversUntilLights(0);
                yield " Day-night match: twilight, when the pink ball starts to move more, is " + until
                        + (until == 1 ? " over" : " overs") + " away.";
            }
            case TWILIGHT -> " Day-night match: it's twilight, when the pink ball swings and seams the most and is"
                    + " hardest to see.";
            case FLOODLIT -> " Day-night match: it's dark, and the pink ball is swinging and seaming under the"
                    + " floodlights.";
            case ORDINARY -> "";
        };
    }
}
