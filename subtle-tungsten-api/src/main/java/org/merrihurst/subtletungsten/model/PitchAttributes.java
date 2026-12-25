package org.merrihurst.subtletungsten.model;

/**
 * How the pitch is playing, with each attribute rated from 0 to 100. A fresh pitch helps the seamers, and as it wears
 * it loses that and offers more uneven bounce and spin instead.
 */
public record PitchAttributes(int seamMovement, int unevenBounce, int spin) {

    /**
     * Spin rises over a match from here to {@link #WORN}'s, but only half as steeply as it once did, from 10 to 70: a
     * fresh pitch gives a finger spinner some grip, and the rough (see {@code Footmarks}) does the rest late on. At
     * the old slope spinners took about an eighth of a Test's first-innings wickets and two fifths of its fourth's.
     * The midpoint is unchanged, so {@link #MIDWAY} is too.
     */
    public static final PitchAttributes FRESH = new PitchAttributes(70, 10, 25);
    public static final PitchAttributes WORN = new PitchAttributes(20, 60, 55);
    /**
     * Halfway between {@link #FRESH} and {@link #WORN}, so it's the pitch a whole match averages out to. An innings
     * played outside a match, such as in the batch simulator, uses this so that it favours neither seam nor spin, nor
     * bat nor ball.
     */
    public static final PitchAttributes MIDWAY = at(0.5);

    /**
     * How much of its wear a pitch shows in a match played in a single day, compared with one spread over days: its
     * attributes only go from this far short of {@link #MIDWAY}'s to as far past them, rather than from fresh to worn.
     * A one-day pitch barely wears, and when it wore fully the side batting second faced far more uneven bounce and
     * spin than the side batting first. At 0.3 it still cost that side about a twentieth of its runs per wicket,
     * which left it short of the side batting first in the shortest formats.
     */
    public static final double ONE_DAY_WEAR = 0.2;

    /**
     * How much of a day's fall in seam movement comes back overnight, as moisture gets back into the pitch. Half
     * means each day starts lower than the one before, but higher than the previous day ended, giving a sawtooth.
     */
    private static final double OVERNIGHT_SEAM_RECOVERY = 0.5;

    /**
     * The pitch for a match played in a single day.
     *
     * @see #at(double, int)
     */
    public static PitchAttributes at(double progress) {
        return at(progress, 1);
    }

    /**
     * Uneven bounce and spin rise steadily over the match. Seam movement falls through each day and partly recovers
     * overnight, so each day starts with less than the day before. It still runs from {@link #FRESH} at the start to
     * {@link #WORN} at the end, and over the match it averages out to {@link #MIDWAY}'s, whatever the number of days,
     * so seamers do about as well over a whole match as before the days counted. A match played in a single day only
     * gets {@link #ONE_DAY_WEAR} of the way from midway towards either end.
     *
     * @param progress how far through the match it is, from 0 at the start to 1 at the end; values outside that range
     *                 are clamped to it
     * @param days     how many days the match is scheduled for, each taking an equal share of the progress; 1 for a
     *                 match that isn't split into days
     * @return the pitch at that point
     */
    public static PitchAttributes at(double progress, int days) {
        return between(FRESH, WORN, progress, days);
    }

    /**
     * Like {@link #at(double, int)}, for a pitch that starts and ends somewhere else, as the different
     * {@link org.merrihurst.subtletungsten.model.pitch.PitchType types} do.
     *
     * @param fresh the pitch at the start of the match
     * @param worn  the pitch at the end of it
     * @param days  how many days the match is scheduled for; only a one-day match, which every limited-overs format
     *              is and no first-class one, is given one, so that's what marks a pitch that barely wears
     */
    public static PitchAttributes between(PitchAttributes fresh, PitchAttributes worn, double progress, int days) {
        if (days < 1) {
            throw new IllegalArgumentException("days must be at least 1, not " + days);
        }
        double p = Math.clamp(progress, 0, 1);
        if (days == 1) {
            // Halfway through it's still the midway pitch, so an innings played outside a match is unchanged
            p = 0.5 + (p - 0.5) * ONE_DAY_WEAR;
        }
        // The last day runs right up to the end of the match, rather than a new day starting at the very end
        int day = Math.min((int) (p * days), days - 1);
        double throughDay = p * days - day;
        // Each day falls by dailyFall, and the night gives back OVERNIGHT_SEAM_RECOVERY of it, so over the match the
        // seam falls by dailyFall * (days - (days - 1) * recovery), which must be the whole way from fresh to worn
        double dailyFall = (fresh.seamMovement - worn.seamMovement)
                / (days - (days - 1) * OVERNIGHT_SEAM_RECOVERY);
        double seam = fresh.seamMovement - dailyFall * (day * (1 - OVERNIGHT_SEAM_RECOVERY) + throughDay);
        return new PitchAttributes(
                (int) Math.round(seam),
                interpolate(fresh.unevenBounce, worn.unevenBounce, p),
                interpolate(fresh.spin, worn.spin, p));
    }

    private static int interpolate(int from, int to, double progress) {
        return (int) Math.round(from + (to - from) * progress);
    }
}
