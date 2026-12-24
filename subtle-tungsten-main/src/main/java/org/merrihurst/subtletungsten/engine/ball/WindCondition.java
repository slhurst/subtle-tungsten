package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BattingHand;

import java.util.Locale;

/**
 * The wind in words, as it blows for the over being bowled. Like {@link WeatherCondition}, it lives beside what the wind
 * does ({@link WindOdds} and {@link Breeze}), so what the user is told can't drift from it.
 *
 * @param name    how strong it is, e.g. {@code "Fresh breeze"}
 * @param detail  which way it blows for this over, and what that does, in sentences
 * @param bearing the way it blows, in degrees clockwise from straight past the bowler as seen from behind the batter,
 *                as the page's picture of the ground has it
 */
public record WindCondition(String name, String detail, int bearing) {

    /** From how many miles an hour a wind is called more than a light breeze, a fresh one and a strong wind. */
    static final double BREEZY_MPH = 8;
    static final double FRESH_MPH = 14;
    static final double STRONG_MPH = 20;

    /** How far off straight up and down the pitch, or straight across it, the wind can be and still be called that. */
    private static final int ROUGHLY = 22;

    /**
     * @param towards the end the over is bowled towards
     * @param hand    the hand of the batter facing, which says which side of the ground is their leg side
     * @return the wind, or {@code null} in a calm, when there's nothing to say
     */
    public static WindCondition of(Wind wind, End towards, BattingHand hand) {
        if (wind.calm()) {
            return null;
        }
        int bearing = bearing(wind, towards);
        // How far round from straight down the ground, and which side of it, as the batter sees it
        int round = bearing > 180 ? 360 - bearing : bearing;
        boolean toTheRight = bearing < 180;
        String side = (hand == BattingHand.LEFT ? "left-hander's " : "right-hander's ")
                + (toTheRight == (hand == BattingHand.LEFT) ? "leg" : "off") + " side";
        boolean up = round < 90 - ROUGHLY;
        boolean down = round > 90 + ROUGHLY;
        boolean across = round > ROUGHLY && round < 180 - ROUGHLY;

        StringBuilder detail = new StringBuilder(strength(wind)).append(" of ").append(Math.round(wind.mph()))
                .append(" mph, blowing ").append(up ? "into the bowler's face" : down ? "from behind the bowler" : "")
                .append(across ? (up || down ? " and " : "") + "across towards the " + side : "").append('.');
        if (across) {
            detail.append(" Hits to that side carry and those to the other are held up, and it helps a ")
                    .append(toTheRight ? "right" : "left").append("-armer swing the ball.");
        }
        if (up) {
            detail.append(" From this end the spinners find drift, but the quicks tire sooner.")
                    .append(across ? "" : " Hits back over the bowler carry.");
        } else if (down) {
            detail.append(" From this end the quicks are a little quicker and tire less, but the spinners get no drift.")
                    .append(across ? "" : " Hits back over the bowler are held up.");
        }
        if (WindOdds.dropped(wind) > 1) {
            detail.append(" High catches are harder to judge.");
        }
        return new WindCondition(strength(wind), detail.insert(0, "A ").replace(2, 3,
                detail.substring(2, 3).toLowerCase(Locale.ROOT)).toString(), bearing);
    }

    /**
     * @return the way the wind blows on the page's picture of the ground, with the bowler's end at the top. On the
     * ground's own bearings a ball bowled towards end A is hit back towards 180, and a right-hander's off side, on the
     * right of the picture, is towards 90 (see {@link GroundEffect#bearing})
     */
    public static int bearing(Wind wind, End towards) {
        return Math.floorMod((towards == End.A ? 180 : 0) - wind.towards(), 360);
    }

    /**
     * @return the wind for the toss and for picking a side, with a space before it, or an empty string for a match
     * played in a calm. Which way it blows is left for when there's a batter to say it from
     */
    static String forecast(MatchWeather weather) {
        if (weather.winds().isEmpty()) {
            return "";
        }
        int least = (int) Math.round(weather.winds().stream().mapToDouble(Wind::mph).min().orElseThrow());
        int most = (int) Math.round(weather.winds().stream().mapToDouble(Wind::mph).max().orElseThrow());
        Wind first = weather.windOn(1);
        double along = Math.abs(Breeze.of(first, End.A).behind());
        double across = Math.abs(Breeze.of(first, End.A).across());
        return " Wind: a " + strength(first).toLowerCase(Locale.ROOT) + " "
                + (along >= across ? "down the pitch" : "across the pitch") + ", "
                + (least == most ? Integer.toString(least) : least + " to " + most) + " mph.";
    }

    private static String strength(Wind wind) {
        return wind.mph() >= STRONG_MPH ? "Strong wind" : wind.mph() >= FRESH_MPH ? "Fresh breeze"
                : wind.mph() >= BREEZY_MPH ? "Breeze" : "Light breeze";
    }
}
