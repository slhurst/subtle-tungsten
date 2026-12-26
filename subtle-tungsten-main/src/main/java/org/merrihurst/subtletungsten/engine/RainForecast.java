package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Draws when rain or bad light will stop a match, from the skies {@link WeatherForecast} drew for it. Like those, the
 * draws must never come from the generator that decides each ball. It's a component of its own so that tests can keep
 * the players on.
 * <p>
 * Clear days are never interrupted. In a multi-day match, each cloudy or overcast day may see a spell of rain, starting
 * at any time and lasting up to the rest of the day, and may close early for bad light. A limited-overs match may be
 * delayed by rain before it starts, and then each side loses the same number of overs, leaving each enough for a
 * result. A league or cup fixture may also be stopped once under way (see {@link #addInPlay}).
 */
@Component
public class RainForecast {
    /**
     * The chance of rain on a cloudy day of a multi-day match, and on an overcast one.
     */
    static final double CLOUDY_RAIN = 0.2;
    static final double OVERCAST_RAIN = 0.5;

    /**
     * The chance that a cloudy day of a multi-day match closes early for bad light, and that an overcast one does.
     */
    static final double CLOUDY_BAD_LIGHT = 0.1;
    static final double OVERCAST_BAD_LIGHT = 0.25;

    /**
     * The most overs bad light takes off the end of a day, unless the time of year says otherwise.
     */
    static final int MOST_LOST_TO_LIGHT = 15;

    /**
     * The chance that rain delays the start of a limited-overs match under a cloudy sky, and under an overcast one.
     */
    static final double CLOUDY_DELAY = 0.1;
    static final double OVERCAST_DELAY = 0.3;

    /**
     * The chance of rain ending a league or cup fixture early in a limited-overs format under a cloudy sky, and under an
     * overcast one.
     */
    static final double CLOUDY_END = 0.04;
    static final double OVERCAST_END = 0.15;

    /**
     * How often that rain washes the fixture out without a ball bowled.
     */
    static final double WASHOUT = 0.3;

    /**
     * The chance that rain which doesn't end a limited-overs fixture still stops play for a while, under a cloudy sky
     * and under an overcast one.
     */
    static final double CLOUDY_INTERRUPTION = 0.06;
    static final double OVERCAST_INTERRUPTION = 0.2;

    /**
     * Adds the rain that stops a limited-overs fixture once it's under way, or washes it out, to weather that already
     * has its delayed start from {@link #addTo}. Only league and cup fixtures have it: a friendly is always played to
     * a result. A multi-day fixture's weather is left as it is, without drawing anything.
     * <p>
     * A stoppage's {@code from} is the overs bowled in the match when it comes, so it can't come before as many as the
     * delayed start lost.
     */
    public MatchWeather addInPlay(MatchWeather weather, MatchType type, RandomGenerator random) {
        if (type.isMultiDay()) {
            return weather;
        }
        Weather.Sky sky = weather.skyOn(1);
        if (sky == Weather.Sky.CLEAR) {
            return weather;
        }
        boolean overcast = sky == Weather.Sky.OVERCAST;
        int delayed = weather.stoppages().stream().mapToInt(Stoppage::overs).sum();
        int overs = type.getMaxOvers() - delayed;
        List<Stoppage> stoppages = new ArrayList<>(weather.stoppages());
        if (random.nextDouble() < (overcast ? OVERCAST_END : CLOUDY_END)) {
            if (random.nextDouble() < WASHOUT) {
                return weather.withStoppages(List.of(new Stoppage(Stoppage.Cause.RAIN, 0, type.getMaxOvers())));
            }
            int from = Math.max(delayed, 1 + random.nextInt(2 * overs - 1));
            stoppages.add(new Stoppage(Stoppage.Cause.RAIN, from, 2 * type.getMaxOvers()));
        } else if (random.nextDouble() < (overcast ? OVERCAST_INTERRUPTION : CLOUDY_INTERRUPTION)) {
            int from = Math.max(delayed, 1 + random.nextInt(2 * overs - 1));
            // Squared, as with a delay, so short stoppages are much commoner than long ones
            double length = random.nextDouble();
            stoppages.add(new Stoppage(Stoppage.Cause.RAIN, from, 1 + (int) (length * length * overs)));
        }
        return weather.withStoppages(stoppages);
    }

    /**
     * What a captain can make of the forecast: how much of a day the weather usually takes under its sky, which says
     * nothing of whether or when it will.
     *
     * @param badLight how much bad light to expect, against the usual ({@link MatchWeather#badLight})
     * @return the overs a whole day of a multi-day match loses to rain and bad light, on average
     */
    public static double expectedLoss(Weather.Sky sky, int oversPerDay, double badLight) {
        // Rain starts at any time of the day and lasts for any share of what's left of it, so a quarter on average
        double rain = oversPerDay / 4.0;
        double light = badLight * MOST_LOST_TO_LIGHT / 2.0;
        return switch (sky) {
            case CLEAR -> 0;
            case CLOUDY -> CLOUDY_RAIN * rain + CLOUDY_BAD_LIGHT * light;
            case OVERCAST -> OVERCAST_RAIN * rain + OVERCAST_BAD_LIGHT * light;
        };
    }

    /**
     * @return the weather with the stoppages of a match at no time of year in particular drawn for it
     */
    public final MatchWeather addTo(MatchWeather weather, MatchType type, RandomGenerator random) {
        return addTo(weather, type, TimeOfYear.UNKNOWN, random);
    }

    /**
     * Rain follows the skies, which are already the season's, so the time of year only moves how likely bad light is
     * and how early it comes.
     *
     * @return the weather with the match's stoppages drawn for it
     */
    public MatchWeather addTo(MatchWeather weather, MatchType type, TimeOfYear time, RandomGenerator random) {
        return weather.withStoppages(type.isMultiDay() ? overDays(weather, type, time, random)
                : delayedStart(weather.skyOn(1), type, random));
    }

    private static List<Stoppage> overDays(MatchWeather weather, MatchType type, TimeOfYear time,
                                           RandomGenerator random) {
        List<Stoppage> stoppages = new ArrayList<>();
        for (int day = 1; day <= type.getDays(); day++) {
            Weather.Sky sky = weather.skyOn(day);
            if (sky == Weather.Sky.CLEAR) {
                continue;
            }
            boolean overcast = sky == Weather.Sky.OVERCAST;
            int end = day * type.getOversPerDay();
            int start = end - type.getOversPerDay();
            int dryFrom = start;
            if (random.nextDouble() < (overcast ? OVERCAST_RAIN : CLOUDY_RAIN)) {
                int from = start + random.nextInt(type.getOversPerDay());
                Stoppage rain = new Stoppage(Stoppage.Cause.RAIN, from, 1 + random.nextInt(end - from));
                stoppages.add(rain);
                dryFrom = rain.end();
            }
            if (random.nextDouble() < (overcast ? OVERCAST_BAD_LIGHT : CLOUDY_BAD_LIGHT) * time.badLightFactor()) {
                int from = Math.max(dryFrom, end - 1 - random.nextInt(time.mostLostToLight()));
                if (from < end) {
                    stoppages.add(new Stoppage(Stoppage.Cause.BAD_LIGHT, from, end - from));
                }
            }
        }
        return stoppages;
    }

    private static List<Stoppage> delayedStart(Weather.Sky sky, MatchType type, RandomGenerator random) {
        double chance = switch (sky) {
            case CLEAR -> 0;
            case CLOUDY -> CLOUDY_DELAY;
            case OVERCAST -> OVERCAST_DELAY;
        };
        if (random.nextDouble() >= chance) {
            return List.of();
        }
        // Squared, so short delays are much commoner than long ones
        double length = random.nextDouble();
        int lost = 1 + (int) (length * length * (type.getMaxOvers() - type.fewestOvers()));
        return List.of(new Stoppage(Stoppage.Cause.RAIN, 0, lost));
    }
}
