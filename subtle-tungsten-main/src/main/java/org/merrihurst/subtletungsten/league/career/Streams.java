package org.merrihurst.subtletungsten.league.career;

import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

/**
 * The generators of a career. They hold no state, so a career loaded from a save draws just as one that was never
 * saved would: each is worked out from the career's seed, what it's for and when.
 */
public final class Streams {

    private Streams() {
    }

    /**
     * @param extra tells apart the generators of one purpose within a week, e.g. a day's fixtures
     * @return the same generator, in the same state, for the same arguments
     */
    public static RandomGenerator of(long seed, Purpose purpose, int season, int week, int extra) {
        SplittableRandom root = new SplittableRandom(seed);
        SplittableRandom split = root;
        for (int i = 0; i <= purpose.ordinal(); i++) {
            split = root.split();
        }
        long when = season * 1_000_003L + week * 1_009L + extra;
        return new SplittableRandom(split.nextLong() ^ new SplittableRandom(when).nextLong());
    }

    public static RandomGenerator of(long seed, Purpose purpose, int season, int week) {
        return of(seed, purpose, season, week, 0);
    }
}
