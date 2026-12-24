package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.pitch.RollerEffect;

import java.util.Locale;

/**
 * What a roller is doing to the pitch, or would, in words for the user, who isn't shown the pitch's ratings.
 */
public final class RollerCondition {

    /** How much moisture or break-up there must be before it's worth remarking on, on {@link RollerEffect}'s scales. */
    private static final double NOTABLE = 0.15;

    /** How much of a rolling's flattening is left when it's said to be wearing off. */
    private static final double WEARING_OFF = 0.4;

    private RollerCondition() {
    }

    /**
     * @return a sentence on what the rollers used so far are doing, with a space before it, or an empty string if it's
     * nothing to remark on
     */
    static String now(RollerEffect rolled) {
        boolean brokenUp = rolled.breakUp() >= NOTABLE;
        if (rolled.latest() == Roller.NONE) {
            return brokenUp ? " Rolling has hastened its break-up." : "";
        }
        String roller = " The " + rolled.latest().label().toLowerCase(Locale.ROOT);
        double left = rolled.flattening() / RollerEffect.expected(rolled.latest(), PitchSurface.NEUTRAL, 1).flattening();
        String flattened = roller + (left < WEARING_OFF ? "'s flattening is wearing off"
                : rolled.latest() == Roller.HEAVY ? " has flattened it for now" : " has flattened it a little for now");
        return flattened + (rolled.moisture() >= NOTABLE ? ", but it brought up some moisture for the seamers."
                : brokenUp ? ", but rolling has hastened its break-up." : ".");
    }

    /**
     * @param pitch    the pitch as it looks, without the features nobody can see
     * @param progress how far through the match it is, from 0 to 1
     * @return what the roller would do if it were used now, in a sentence, for choosing one
     */
    public static String expected(Roller roller, PitchSurface pitch, double progress) {
        if (roller == Roller.NONE) {
            return "Leaves the pitch as it is.";
        }
        RollerEffect effect = RollerEffect.expected(roller, pitch, progress);
        String flattens = roller == Roller.HEAVY ? "Flattens the pitch for an hour or so"
                : "Flattens the pitch a little for an hour or so";
        return flattens + (effect.moisture() >= NOTABLE ? ", but brings up moisture for the seamers."
                : effect.breakUp() >= NOTABLE ? ", but hastens its break-up after that." : ".");
    }

    /**
     * @param before what it was used before, e.g. {@code "the innings"}
     * @return what's said of a roller as play starts after it, or {@code null} if none was used
     */
    public static String used(Roller roller, String side, String before, PitchSurface pitch, double progress) {
        if (roller == Roller.NONE) {
            return null;
        }
        RollerEffect effect = RollerEffect.expected(roller, pitch, progress);
        return side + " had the " + roller.label().toLowerCase(Locale.ROOT) + " on the pitch before " + before
                + (effect.moisture() >= NOTABLE ? ", which may have brought up some moisture"
                : effect.breakUp() >= NOTABLE ? ", which should flatten it for now but hasten its break-up"
                : ", which should flatten it for a while");
    }
}
