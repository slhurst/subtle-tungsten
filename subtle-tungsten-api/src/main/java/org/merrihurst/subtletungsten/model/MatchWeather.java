package org.merrihurst.subtletungsten.model;

import java.util.List;
import java.util.Objects;

/**
 * The weather for a whole match, drawn when the match is made, so it's the same however the match is played and
 * survives a restart.
 *
 * @param skies the sky for each day of a multi-day match, first day first, or a single sky for a match played in a day
 * @param dew   whether dew will settle in the evening, under lights. Only a limited-overs match played into the night
 *              has it, and only its second innings is bowled in it
 * @param stoppages when rain or bad light keeps the players off, in the order they come, without overlapping. Nobody in
 *                  the match, user or computer, is told of one before it comes
 */
public record MatchWeather(List<Weather.Sky> skies, boolean dew, List<Stoppage> stoppages) {

    /**
     * The weather of a match from before the weather counted: some cloud all match, and no dew. Every delivery is
     * bowled in {@link Weather#NEUTRAL}, and play is never stopped.
     */
    public static final MatchWeather NEUTRAL = new MatchWeather(List.of(Weather.Sky.CLOUDY), false);

    public MatchWeather {
        skies = List.copyOf(Objects.requireNonNull(skies, "skies"));
        if (skies.isEmpty()) {
            throw new IllegalArgumentException("A match needs the sky for at least one day");
        }
        stoppages = List.copyOf(Objects.requireNonNull(stoppages, "stoppages"));
        for (int i = 1; i < stoppages.size(); i++) {
            if (stoppages.get(i).from() < stoppages.get(i - 1).end()) {
                throw new IllegalArgumentException("Stoppages must be in order and not overlap");
            }
        }
    }

    /**
     * Weather that never stops play.
     */
    public MatchWeather(List<Weather.Sky> skies, boolean dew) {
        this(skies, dew, List.of());
    }

    /**
     * @return this weather, with these stoppages instead
     */
    public MatchWeather withStoppages(List<Stoppage> stoppages) {
        return new MatchWeather(skies, dew, stoppages);
    }

    /**
     * @param day the day, counting from 1, or 0 for a match that isn't split into days (see {@link Match#day()}). A
     *            day beyond those listed has the last day's sky
     */
    public Weather.Sky skyOn(int day) {
        return skies.get(Math.clamp(day - 1, 0, skies.size() - 1));
    }

    /**
     * @param day     as for {@link #skyOn}
     * @param dewTime whether the delivery is bowled late enough for any dew to have settled: in the evening, under
     *                lights, so in the second innings of a day/night match
     * @return the weather for a delivery bowled then
     */
    public Weather at(int day, boolean dewTime) {
        return new Weather(skyOn(day), dew && dewTime);
    }
}
