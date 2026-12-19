package org.merrihurst.career.squad;

/**
 * How a player is, part way through a season: what carries from one fixture to the next. What a fixture does to it, and
 * the luck of the day, are the sport's (its {@link Conditioning}); this is only how it carries and fades.
 *
 * @param form        rolling form, in the sport's rating points
 * @param load        carried tiredness, in the sport's measure of effort
 * @param asOfDay     the day of the season (numbered from 0 on its first Monday) that form and load are as of
 * @param fitFromDay  the first day the player is fit again; no later than {@code asOfDay} if they aren't injured
 * @param appearances the fixtures played this season, which the winter's development counts
 * @param captained   the fixtures of those in which they captained their side, which the winter counts as experience
 *                    of the job
 */
public record PlayerCondition(double form, double load, int asOfDay, int fitFromDay, int appearances,
                              int captained) {
    /** The share of carried tiredness still felt after a day: half is gone in a little over five days. */
    static final double LOAD_KEPT_PER_DAY = 0.88;

    /** The share of form still there after a day without playing, so that a month off loses over half. */
    static final double FORM_KEPT_PER_DAY = 0.97;

    /** The furthest form can go either way, in rating points. */
    public static final int FORM_LIMIT = 15;

    /**
     * A condition with no fixtures captained.
     */
    public PlayerCondition(double form, double load, int asOfDay, int fitFromDay, int appearances) {
        this(form, load, asOfDay, fitFromDay, appearances, 0);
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
     * How sure of themselves the player is from the matches before, as {@code PlayerMind.confidence} has it: their
     * rolling form against the furthest it can go, which a run of good games against what's expected of them (in
     * cricket, of scores or wickets) lifts and a run of failures lowers, and time off fades (see {@link #restedTo}).
     * It's the carried part of form only, without the luck on the day, as a player knows how they've been going but
     * not how the day will go.
     *
     * @return from -1, out of form as far as it goes, through 0, which changes nothing, to 1
     */
    public double confidence() {
        return Math.clamp(form / FORM_LIMIT, -1, 1);
    }
}
