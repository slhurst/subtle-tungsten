package org.merrihurst.subtletungsten.engine.moment;

/**
 * The user's setting for how much they want to be shown: a moment is played only if it weighs at least this much.
 * {@link MomentRule}'s weights are set against these, so the two change together.
 */
public enum MomentThreshold {
    /** Nothing is heavy enough. */
    OFF(Moment.MAX_WEIGHT + 1),
    /**
     * The default: milestones, reviews, hat-tricks, results, the wickets that change an innings, and whatever
     * happens while the match is on the line.
     */
    BIG_MOMENTS(70),
    /** Every wicket, six and dropped chance as well, and fours while the match is on the line. */
    EVERY_WICKET_AND_SIX(40);

    public static final MomentThreshold DEFAULT = BIG_MOMENTS;

    private final int weight;

    MomentThreshold(int weight) {
        this.weight = weight;
    }

    /**
     * @return the least a moment can weigh and still be shown
     */
    public int weight() {
        return weight;
    }

    public boolean lets(Moment moment) {
        return moment.weight() >= weight;
    }
}
