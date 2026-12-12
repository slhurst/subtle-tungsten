package org.merrihurst.subtletungsten.engine.moment;

/**
 * What rides on the match beyond the match itself, e.g. a cup tie, or a fixture that settles a title, promotion or
 * relegation. How close the match is isn't part of it: {@link MomentRule} sees that for itself.
 *
 * @param lift what it adds to the weight of every moment of the match, from 0 to {@link Moment#MAX_WEIGHT}
 */
public record Stakes(int lift) {

    /** A match with nothing riding on it but itself, such as one outside a career. */
    public static final Stakes NONE = new Stakes(0);

    public Stakes {
        if (lift < 0 || lift > Moment.MAX_WEIGHT) {
            throw new IllegalArgumentException("Stakes lift a moment by 0 to " + Moment.MAX_WEIGHT + ", not " + lift);
        }
    }
}
