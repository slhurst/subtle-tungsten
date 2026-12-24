package org.merrihurst.subtletungsten.engine;

import java.util.List;
import java.util.Objects;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * Decides whether a batter plays one of the {@linkplain UnorthodoxShots unorthodox shots} their mind says they may.
 * <p>
 * It draws from a generator of its own, as {@link Fumbling} does, and only for a ball the batter may play one at, so the
 * numbers that decide every other thing about a match are those they were before anybody improvised. Batters are only
 * asked about balls that land somewhere, so the simulator's neutral mode draws nothing.
 */
public final class Improvising {

    /** Mixed into a match's seed to give its improvising a stream of its own (see {@link #forMatch}). */
    private static final long SALT = 0x52414D50L;

    /** Where the draws come from, or {@code null} for batters who {@linkplain #never() never improvise}. */
    private final Supplier<RandomGenerator> random;

    private Improvising(Supplier<RandomGenerator> random) {
        this.random = random;
    }

    /**
     * Batters who play by the coaching book, for a caller who hasn't chosen how they improvise, such as a test that says
     * where every ball is hit.
     */
    public static Improvising never() {
        return new Improvising(null);
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    public static Improvising unseeded() {
        return new Improvising(ThreadLocalRandom::current);
    }

    /**
     * For a seeded simulation. The generator isn't thread-safe, so it must only be used for one innings at a time.
     */
    public static Improvising seeded(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        return new Improvising(() -> random);
    }

    /**
     * For a seeded match: a generator worked out from the match's seed alone, for the reasons
     * {@link Fumbling#forMatch}'s is.
     */
    public static Improvising forMatch(long seed) {
        return seeded(new SplittableRandom(seed ^ SALT));
    }

    /**
     * @return whether these batters ever improvise, so that they needn't be asked what they might play if not
     */
    boolean improvises() {
        return random != null;
    }

    /**
     * @param options the unorthodox shots the batter may play at the ball
     * @return the one they play, or {@code null} if they play an orthodox shot
     */
    UnorthodoxShots.Option choose(List<UnorthodoxShots.Option> options) {
        if (random == null || options.isEmpty()) {
            return null;
        }
        double draw = random.get().nextDouble();
        for (UnorthodoxShots.Option option : options) {
            draw -= option.chance();
            if (draw < 0) {
                return option;
            }
        }
        return null;
    }
}
