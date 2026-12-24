package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Wind;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Draws the wind for a match when it's made: how strong it is and which way it blows over the ground, for each day.
 * <p>
 * Unlike the rest of the weather's ({@link WeatherForecast}), its draws come from a generator worked out from the
 * match's seed alone, as {@link Fumbling#forMatch} is, so that a match has the sky, rain, pitch and coin it had before
 * the wind counted. It goes by nothing but the seed and how many days there are: every time of year is as windy.
 */
public final class WindForecast {

    /** The chance of a day still enough to play as every match did before the wind counted. */
    static final double CALM = 0.3;

    /**
     * About how strong the wind is on average in a match that isn't calm, and the least and the most it can be: from
     * what a captain would just notice to about as much as cricket is comfortably played in.
     */
    static final double MEAN_MPH = 12;
    static final double LEAST_MPH = 4;
    static final double MOST_MPH = 28;

    /** How far the wind's strength on a day typically strays from the average. */
    static final double SPREAD_MPH = 5;

    /** How far the wind typically goes round, and rises or drops, from one day to the next. */
    static final double SHIFT_DEGREES = 25;
    static final double SHIFT_MPH = 3;

    /** Mixed into a match's seed to give its wind a stream of its own. */
    private static final long SALT = 0x57494E4453L;

    private WindForecast() {
    }

    /**
     * @param seed the match's, or a number drawn for this one
     * @return the wind on each of the match's days, first day first. A calm match is calm throughout, as a settled
     * spell of weather is; a windy one shifts a little from day to day, but never drops altogether
     */
    public static List<Wind> forMatch(MatchType type, long seed) {
        SplittableRandom random = new SplittableRandom(seed ^ SALT);
        if (random.nextDouble() < CALM) {
            return List.of();
        }
        int days = type.isMultiDay() ? type.getDays() : 1;
        double mph = strength(MEAN_MPH + SPREAD_MPH * random.nextGaussian());
        double towards = random.nextInt(360);
        List<Wind> winds = new ArrayList<>(days);
        winds.add(new Wind(mph, (int) towards));
        while (winds.size() < days) {
            mph = strength(mph + SHIFT_MPH * random.nextGaussian());
            towards += SHIFT_DEGREES * random.nextGaussian();
            winds.add(new Wind(mph, (int) Math.round(towards)));
        }
        return List.copyOf(winds);
    }

    /**
     * As {@link #forMatch}, for a match played again on another day, whose wind is its own.
     *
     * @param attempt which time it's being played, counting from 0
     */
    public static List<Wind> forAttempt(MatchType type, long seed, int attempt) {
        return forMatch(type, attempt == 0 ? seed : new SplittableRandom(seed + attempt).nextLong());
    }

    private static double strength(double mph) {
        // Whole miles an hour, as a forecast gives it
        return Math.round(Math.clamp(mph, LEAST_MPH, MOST_MPH));
    }
}
