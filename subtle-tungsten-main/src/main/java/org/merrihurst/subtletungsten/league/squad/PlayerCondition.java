package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.engine.Workload;

import java.util.random.RandomGenerator;

/**
 * How a player is, part way through a season: what carries from one fixture to the next.
 *
 * @param form        rolling form, in the rating points of {@code Player.form}
 * @param load        carried tiredness, in overs of a fast bowler's effort, as {@code Workload.Tiredness.workload}
 * @param asOfDay     the day of the season (see {@link SeasonDays}) that form and load are as of
 * @param fitFromDay  the first day the player is fit again; no later than {@code asOfDay} if they aren't injured
 * @param appearances the fixtures played this season, which the winter's development counts
 * @param captained   the fixtures of those in which they captained their side, which the winter counts as experience
 *                    of the job (see {@code league.cricket.Development.captaincy}). A career saved before it was kept reads as none
 */
public record PlayerCondition(double form, double load, int asOfDay, int fitFromDay, int appearances,
                              int captained) {
    /** The share of carried tiredness still felt after a day: half is gone in a little over five days. */
    static final double LOAD_KEPT_PER_DAY = 0.88;

    /** The share of form still there after a day without playing, so that a month off loses over half. */
    static final double FORM_KEPT_PER_DAY = 0.97;

    /** The part of a match's drawn form that is luck on the day rather than carried. */
    static final double DAY_SHARE = 1.0 / 3;

    /** The furthest form can go either way, which matches {@code Form}'s own limit. */
    static final int FORM_LIMIT = 15;

    /**
     * A condition with no fixtures captained.
     */
    public PlayerCondition(double form, double load, int asOfDay, int fitFromDay, int appearances) {
        this(form, load, asOfDay, fitFromDay, appearances, 0);
    }

    /**
     * A player starting a season rested and fit, in whatever form chance gives them.
     */
    public static PlayerCondition atStartOfSeason(RandomGenerator random) {
        return new PlayerCondition(Form.draw(random), 0, 0, 0, 0);
    }

    /**
     * @return this condition after resting until the given day, or unchanged if that day isn't later
     */
    public PlayerCondition restedTo(int day) {
        int days = day - asOfDay;
        if (days <= 0) {
            return this;
        }
        return new PlayerCondition(form * Math.pow(FORM_KEPT_PER_DAY, days), load * Math.pow(LOAD_KEPT_PER_DAY, days),
                day, fitFromDay, appearances, captained);
    }

    public PlayerCondition injuredFor(int weeks) {
        return new PlayerCondition(form, load, asOfDay, Math.max(fitFromDay, asOfDay + weeks * 7), appearances,
                captained);
    }

    public boolean fitOn(int day) {
        return day >= fitFromDay;
    }

    /**
     * @return how many more weeks the player is out from the given day, or 0 if they're fit
     */
    public int weeksOut(int day) {
        return Math.ceilDiv(Math.max(0, fitFromDay - day), 7);
    }

    /**
     * @return the form to play a match in: the rolling form and a little luck on the day
     */
    public int matchForm(RandomGenerator random) {
        return matchForm(random, 0);
    }

    /**
     * @param lift what the club's head coach adds, in rating points, before the form is rounded, so that nothing
     *             changes with the usual head coach
     * @return the form to play a match in: the rolling form, the coach's lift and a little luck on the day
     */
    public int matchForm(RandomGenerator random, double lift) {
        return Math.clamp(Math.round(form + Form.draw(random) * DAY_SHARE + lift), -FORM_LIMIT, FORM_LIMIT);
    }

    /**
     * How sure of themselves the player is from the matches before, as {@code PlayerMind.confidence} has it: their
     * rolling form against the furthest it can go, which a run of scores or wickets against what's expected of them
     * lifts and a run of failures lowers, and time off fades (see {@link #restedTo}). It's the carried part of form
     * only, without the luck on the day, as a player knows how they've been going but not how the day will go.
     *
     * @return from -1, out of form as far as it goes, through 0, which changes nothing, to 1
     */
    public double confidence() {
        return Math.clamp(form / FORM_LIMIT, -1, 1);
    }

    /**
     * @return the tiredness to start a match with, for {@code Workload.of(match, atStart)}
     */
    public Workload.Tiredness tiredness() {
        return new Workload.Tiredness(0, load);
    }
}
