package org.merrihurst.subtletungsten.model;

/**
 * How the pitch is playing, with each attribute rated from 0 to 100. A fresh pitch helps the seamers, and as it wears
 * it loses that and offers more uneven bounce and spin instead.
 * <p>
 * Only {@link #unevenBounce()} and {@link #spin()} affect the simulation so far.
 */
public record PitchAttributes(int seamMovement, int unevenBounce, int spin) {

    public static final PitchAttributes FRESH = new PitchAttributes(70, 10, 10);
    public static final PitchAttributes WORN = new PitchAttributes(20, 60, 70);
    /**
     * Halfway between {@link #FRESH} and {@link #WORN}, so it's the pitch a whole match averages out to. An innings
     * played outside a match, such as in the batch simulator, uses this so that it favours neither seam nor spin, nor
     * bat nor ball.
     */
    public static final PitchAttributes MIDWAY = at(0.5);

    /**
     * @param progress how far through the match it is, from 0 at the start to 1 at the end; values outside that range
     *                 are clamped to it
     * @return the pitch at that point, moving steadily from {@link #FRESH} to {@link #WORN}
     */
    public static PitchAttributes at(double progress) {
        double p = Math.clamp(progress, 0, 1);
        return new PitchAttributes(
                interpolate(FRESH.seamMovement, WORN.seamMovement, p),
                interpolate(FRESH.unevenBounce, WORN.unevenBounce, p),
                interpolate(FRESH.spin, WORN.spin, p));
    }

    private static int interpolate(int from, int to, double progress) {
        return (int) Math.round(from + (to - from) * progress);
    }
}
