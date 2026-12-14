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
        return seeded(seed, purpose, season * 1_000_003L + week * 1_009L + extra);
    }

    /**
     * Like {@link #of(long, Purpose, int, int, int)}, for an id too large to be added to the week without running into
     * another week's. It's a different stream from the {@code int} one's for the same numbers, so changing a caller
     * from one to the other changes how saved careers draw.
     *
     * @param extra tells apart the generators of one purpose within a week, e.g. a fixture's id
     */
    public static RandomGenerator of(long seed, Purpose purpose, int season, int week, long extra) {
        long weekKey = season * 1_000_003L + week * 1_009L;
        // The id is scrambled before it's mixed in, so that it can't make up for a difference between weeks
        return seeded(seed, purpose, new SplittableRandom(weekKey).nextLong() + extra);
    }

    private static RandomGenerator seeded(long seed, Purpose purpose, long when) {
        SplittableRandom root = new SplittableRandom(seed);
        SplittableRandom split = root;
        for (int i = 0; i <= purpose.ordinal(); i++) {
            split = root.split();
        }
        return new SplittableRandom(split.nextLong() ^ new SplittableRandom(when).nextLong());
    }

    public static RandomGenerator of(long seed, Purpose purpose, int season, int week) {
        return of(seed, purpose, season, week, 0);
    }
}
