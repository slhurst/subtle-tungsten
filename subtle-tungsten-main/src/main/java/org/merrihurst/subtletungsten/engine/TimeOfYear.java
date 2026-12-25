package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.pitch.PitchType;

/**
 * What the time of year does to a fixture's conditions ({@code docs/time-of-year.md}): a cool, cloudy, wet spring of
 * green pitches, a dry high summer good for batting, and a dry end to the season on worn squares that turn, whose
 * September days are damper and end early in poor light.
 * <p>
 * It holds chances and draws nothing: {@link WeatherForecast}, {@link RainForecast} and {@link PitchPreparation} compare
 * the numbers they always drew with these instead of their usual ones. {@link #UNKNOWN}, which every match outside a
 * career has, holds the usual ones, so it plays exactly as before there was a time of year. The six months' chances
 * average to the usual ones, so a season as a whole has about the conditions the engine is calibrated in. Bad light is
 * balanced by the overs it costs, to within a few per cent, as its two numbers and the month's cloud multiply together.
 * Four-day cricket, played mostly in spring and September, still loses a little more time than it would with none.
 */
public enum TimeOfYear {
    /** No time of year at all, for a match outside a career. */
    UNKNOWN(null, new Skies(WeatherForecast.CLEAR, WeatherForecast.OVERCAST), 1,
            new Light(1, RainForecast.MOST_LOST_TO_LIGHT),
            new Pitches(PitchPreparation.UNUSUAL, PitchPreparation.UNUSUAL, PitchPreparation.UNUSUAL), 0, null, null),
    APRIL("April", new Skies(0.26, 0.30), 0.9, new Light(1.3, 17), new Pitches(0.38, 0.04, 0.06), 4,
            "often cool and cloudy, with rain about",
            "Pitches are damp, so green seamers are common and dustbowls rare."),
    MAY("May", new Skies(0.36, 0.22), 0.9, new Light(0.8, 14), new Pitches(0.22, 0.07, 0.13), 2,
            "still changeable, but warming up",
            "Pitches still hold some damp, so there are more green seamers than usual and few dustbowls."),
    JUNE("June", new Skies(0.44, 0.16), 0.8, new Light(0.5, 10), new Pitches(0.10, 0.11, 0.21), 0,
            "mostly fine, with long light evenings",
            "Pitches are drying out, so there are more roads than usual."),
    JULY("July", new Skies(0.50, 0.12), 0.9, new Light(0.5, 10), new Pitches(0.05, 0.17, 0.24), -1,
            "the driest and clearest of the season",
            "Pitches are hard and dry, so roads are common and green seamers rare."),
    AUGUST("August", new Skies(0.48, 0.14), 1.15, new Light(0.9, 14), new Pitches(0.05, 0.24, 0.18), -2.5,
            "dry and clear, with more dew in the evenings",
            "Squares are worn and dry, so dustbowls are common and green seamers rare."),
    SEPTEMBER("September", new Skies(0.36, 0.26), 1.35, new Light(1.5, 20), new Pitches(0.10, 0.27, 0.08), -2.5,
            "damper again, with cloudy days and the light going early",
            "Squares are at their most worn, so dustbowls are common and roads rare.");

    /** How many weeks of the season each month has, the first of them April's. */
    static final int WEEKS_A_MONTH = 4;

    /**
     * How much likelier or less likely than usual a type of pitch must be before it's worth remarking on: enough that
     * May's few dustbowls are, and June's few more roads aren't.
     */
    private static final double NOTABLE = 0.065;

    private final String label;
    private final Skies skies;
    private final double dewFactor;
    private final Light light;
    private final Pitches pitches;
    private final double seamLean;
    private final String weather;
    private final String squares;

    TimeOfYear(String label, Skies skies, double dewFactor, Light light, Pitches pitches, double seamLean,
               String weather, String squares) {
        this.label = label;
        this.skies = skies;
        this.dewFactor = dewFactor;
        this.light = light;
        this.pitches = pitches;
        this.seamLean = seamLean;
        this.weather = weather;
        this.squares = squares;
    }

    /**
     * The chances of a clear sky and of an overcast one. The rest are cloudy.
     */
    private record Skies(double clear, double overcast) {
    }

    /**
     * @param factor how likely bad light is to end a day early, against the usual
     * @param most   the most overs it takes
     */
    private record Light(double factor, int most) {
    }

    /**
     * The chances of each type of pitch but a balanced one, where the ground's leaning doesn't decide it.
     */
    private record Pitches(double greenSeamer, double dustbowl, double road) {
    }

    /**
     * @param week the week of the season, from 1. Every calendar keeps its fixtures within the season's weeks, so one
     *             outside them is a mistake in the scheduling
     * @throws IllegalArgumentException if the season has no such week
     */
    public static TimeOfYear ofWeek(int week) {
        int month = (week - 1) / WEEKS_A_MONTH;
        if (week < 1 || month > SEPTEMBER.ordinal() - APRIL.ordinal()) {
            throw new IllegalArgumentException("The season has no week " + week);
        }
        return values()[APRIL.ordinal() + month];
    }

    double clear() {
        return skies.clear();
    }

    double overcast() {
        return skies.overcast();
    }

    /**
     * How likely dew is under the lights, against the usual: likeliest as the nights draw in.
     */
    double dewFactor() {
        return dewFactor;
    }

    double badLightFactor() {
        return light.factor();
    }

    int mostLostToLight() {
        return light.most();
    }

    /**
     * How many overs bad light should cost under a grey sky, against the usual: how likely it is by how long it lasts.
     */
    double badLightCost() {
        return light.factor() * light.most() / RainForecast.MOST_LOST_TO_LIGHT;
    }

    /**
     * @return the chance of the type where the ground's leaning doesn't decide it
     */
    double chance(PitchType type) {
        return switch (type) {
            case GREEN_SEAMER -> pitches.greenSeamer();
            case DUSTBOWL -> pitches.dustbowl();
            case ROAD -> pitches.road();
            case BALANCED -> 1 - pitches.greenSeamer() - pitches.dustbowl() - pitches.road();
        };
    }

    /**
     * @return how much likelier than usual the type is, which is also how much easier it is to prepare on purpose:
     * nobody can bake a dustbowl in April
     */
    double shift(PitchType type) {
        return this == UNKNOWN ? 0 : chance(type) - UNKNOWN.chance(type);
    }

    /**
     * How many rating points more than usual a seamer is worth beside a spinner, going by the pitches and skies to
     * expect, which the selectors weigh. It's negative when the spinners are worth more. It's judged by hand from what
     * the month's green seamers, dustbowls and cloud are worth to each, so changing those means looking at it again.
     */
    public double seamLean() {
        return seamLean;
    }

    /**
     * @return whether the time of year makes this pitch notably easier to prepare than usual
     */
    public boolean helps(PitchType type) {
        return shift(type) >= NOTABLE;
    }

    /**
     * @return whether the time of year makes this pitch notably harder to prepare than usual
     */
    public boolean hinders(PitchType type) {
        return shift(type) <= -NOTABLE;
    }

    /**
     * @return the month's weather and pitches in words, such as {@code "April is often cool and cloudy, with rain
     * about. Pitches are damp, so green seamers are common and dustbowls rare."}
     * @throws IllegalStateException for {@link #UNKNOWN}, of which there's nothing to say
     */
    public String describe() {
        return label() + " is " + weather + ". " + squares;
    }

    /**
     * @throws IllegalStateException for {@link #UNKNOWN}, which has no name
     */
    public String label() {
        if (label == null) {
            throw new IllegalStateException("There's no time of year to describe");
        }
        return label;
    }
}
