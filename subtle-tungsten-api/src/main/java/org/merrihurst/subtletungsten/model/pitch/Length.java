package org.merrihurst.subtletungsten.model.pitch;

/**
 * The length a ball pitches on. What counts as each length depends on how fast the ball is: a spinner's ball dips and
 * bounces less, so their good length is much fuller than a fast bowler's.
 */
public enum Length {
    /** It would land behind the stumps, so reaches the batter without bouncing. */
    FULL_TOSS(0, 0),
    /** At the batter's feet. */
    YORKER(1, 2),
    /** Pitched up to drive. */
    FULL(3, 6),
    /** Where the batter can't tell whether to come forward or go back. */
    GOOD(5, 8),
    BACK_OF_LENGTH(6.5, 10),
    /** Short enough to pull, cut or duck. */
    SHORT(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);

    /** The speed at which the spinner's lengths apply, and anything slower. */
    static final int SPIN_MPH = 50;

    /** The speed at which the fast bowler's lengths apply, and anything quicker. */
    static final int PACE_MPH = 85;

    /** Where this length ends and the next begins, in metres from the stumps, for a spinner and for a fast bowler. */
    private final double spinUpToM;
    private final double paceUpToM;

    Length(double spinUpToM, double paceUpToM) {
        this.spinUpToM = spinUpToM;
        this.paceUpToM = paceUpToM;
    }

    /**
     * The length a spot is for a ball of this speed. Between a spinner's speed and a fast bowler's, the lengths move
     * evenly from one to the other. A ball exactly on the boundary between two lengths counts as the fuller one.
     */
    public static Length of(PitchSpot spot, int speedInMph) {
        for (Length length : values()) {
            if (spot.fromStumpsM() <= length.upToM(speedInMph)) {
                return length;
            }
        }
        // Only reached for a spot beyond every length's end, which SHORT's infinite one rules out
        throw new IllegalStateException("No length for " + spot);
    }

    /**
     * @return where this length ends, in metres from the stumps, for a ball of this speed
     */
    public double upToM(int speedInMph) {
        if (Double.isInfinite(paceUpToM)) {
            // Interpolating between two infinities would give NaN
            return paceUpToM;
        }
        double pace = Math.clamp((speedInMph - SPIN_MPH) / (double) (PACE_MPH - SPIN_MPH), 0, 1);
        return spinUpToM + (paceUpToM - spinUpToM) * pace;
    }
}
