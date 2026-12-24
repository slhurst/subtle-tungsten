package org.merrihurst.subtletungsten.model;

import java.util.List;
import java.util.Objects;

/**
 * The evenings of a day-night match, as one of its inningses meets them. Play starts in the afternoon, breaks for
 * dinner and tea where a day match breaks for lunch and tea, and ends after dark: the sun goes down through the last
 * third of the middle session and the first third of the last one, and the rest is under the floodlights.
 * <p>
 * Whether a match is a day-night one is the match's ({@link Match#dayNight()}), not its format's, as a Test is a Test
 * whenever it's played. An innings is told by the match it's part of (see {@link Match#withInnings}), so that whoever
 * is given only the innings, such as the captain taking a new ball, knows how far off the lights are. It follows from
 * the match, so it's never saved.
 *
 * @param startElapsed how much of the match's time had gone when the innings started, in overs
 * @param oversPerDay  how many overs a day lasts
 * @param stoppages    when rain stops play, in the order they come. Nobody is told of one before it comes: they only
 *                     say what time it is once some overs have been bowled
 */
public record DayNight(int startElapsed, int oversPerDay, List<Stoppage> stoppages) {

    /** How far through the day's overs twilight begins: two thirds of the way through the middle session. */
    private static final double TWILIGHT_FROM = 5 / 9.0;

    /** How far through the day's overs it's dark: a third of the way through the last session. */
    private static final double DARK_FROM = 7 / 9.0;

    public DayNight {
        stoppages = List.copyOf(Objects.requireNonNull(stoppages, "stoppages"));
        if (startElapsed < 0 || oversPerDay < 1) {
            throw new IllegalArgumentException("A day-night match is played over days of at least an over");
        }
    }

    /**
     * @return the evenings as the match's next innings will meet them
     */
    static DayNight ofNextInnings(Match match) {
        return new DayNight(match.oversElapsed(), match.type().getOversPerDay(), match.weather().stoppages());
    }

    /**
     * @return the weather for a day-night match: the lights are on, so bad light never stops play, and none is to be
     * expected whatever the time of year, though rain stops it as ever
     */
    static MatchWeather underLights(MatchWeather weather) {
        List<Stoppage> rain = weather.stoppages().stream()
                .filter(s -> s.cause() != Stoppage.Cause.BAD_LIGHT).toList();
        return new MatchWeather(weather.skies(), weather.dew(), rain, 0, weather.winds());
    }

    /**
     * @param elapsed how much of the match's time has gone, in overs, as {@link Match#oversElapsed()} counts it
     * @return the light the next over is bowled in
     */
    public static PlayingLight lightAt(int elapsed, int oversPerDay) {
        int today = elapsed % oversPerDay;
        return today < twilightFrom(oversPerDay) ? PlayingLight.AFTERNOON
                : today < (int) Math.round(oversPerDay * DARK_FROM) ? PlayingLight.TWILIGHT : PlayingLight.FLOODLIT;
    }

    private static int twilightFrom(int oversPerDay) {
        return (int) Math.round(oversPerDay * TWILIGHT_FROM);
    }

    /**
     * @param overs the overs of this innings bowled so far
     * @return the light the next over of the innings is bowled in
     */
    public PlayingLight lightAfter(int overs) {
        return lightAt(elapsedAfter(overs), oversPerDay);
    }

    /**
     * @param overs the overs of this innings bowled so far
     * @return how many overs will be bowled before the next one at twilight, or 0 if play is under the lights now
     */
    public int oversUntilLights(int overs) {
        return Math.max(0, twilightFrom(oversPerDay) - elapsedAfter(overs) % oversPerDay);
    }

    /**
     * @param elapsed how much of the match's time has gone, in overs
     * @return how many of the overs left today will be bowled under the lights
     */
    public static int oversLeftUnderLights(int elapsed, int oversPerDay) {
        return oversPerDay - Math.max(twilightFrom(oversPerDay), elapsed % oversPerDay);
    }

    private int elapsedAfter(int overs) {
        return Stoppage.elapsedAfter(stoppages, startElapsed, overs);
    }
}
