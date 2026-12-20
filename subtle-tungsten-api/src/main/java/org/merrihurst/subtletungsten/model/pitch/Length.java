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

    /** The lengths, kept because {@code values()} copies them each time it's asked, which is several times a ball. */
    private static final Length[] LENGTHS = values();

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
        // How far the speed is from a spinner's to a fast bowler's is the same for every length, so it's worked out once
        double pace = pace(speedInMph);
        for (Length length : LENGTHS) {
            if (length != SHORT && spot.fromStumpsM() <= length.upToM(pace)) {
                return length;
            }
        }
        return SHORT;
    }

    /**
     * @return the middle of this length, in metres from the stumps, for a ball of this speed, which is where a bowler
     * aiming for it aims
     */
    public double middleM(int speedInMph) {
        return switch (this) {
            case FULL_TOSS -> -halfWidthM(speedInMph);
            case SHORT -> BACK_OF_LENGTH.upToM(speedInMph) + halfWidthM(speedInMph);
            case YORKER, FULL, GOOD, BACK_OF_LENGTH -> upToM(speedInMph) - halfWidthM(speedInMph);
        };
    }

    /**
     * @return half of how long this length is, in metres, for a ball of this speed. A full toss and a short ball have
     * no far end, so are taken to be as long as a yorker and back of a length
     */
    public double halfWidthM(int speedInMph) {
        Length measured = switch (this) {
            case FULL_TOSS -> YORKER;
            case SHORT -> BACK_OF_LENGTH;
            case YORKER, FULL, GOOD, BACK_OF_LENGTH -> this;
        };
        // The lengths are declared from fullest to shortest, so each starts where the one declared before it ends
        return (measured.upToM(speedInMph) - LENGTHS[measured.ordinal() - 1].upToM(speedInMph)) / 2;
    }

    /**
     * @return where this length ends, in metres from the stumps, for a ball of this speed
     */
    public double upToM(int speedInMph) {
        return upToM(pace(speedInMph));
    }

    /**
     * @return how far a speed is from a spinner's, 0, to a fast bowler's, 1
     */
    private static double pace(int speedInMph) {
        return Math.clamp((speedInMph - SPIN_MPH) / (double) (PACE_MPH - SPIN_MPH), 0, 1);
    }

    private double upToM(double pace) {
        if (Double.isInfinite(paceUpToM)) {
            // Interpolating between two infinities would give NaN
            return paceUpToM;
        }
        return spinUpToM + (paceUpToM - spinUpToM) * pace;
    }
}
