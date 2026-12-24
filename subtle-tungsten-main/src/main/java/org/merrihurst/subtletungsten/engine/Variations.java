package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/**
 * The chance in bowling variations: whether a bowler feels like one, and whether the batter picks it. What makes either
 * likelier is for their minds ({@link VariationChooser} and {@link VariationReader}), which draw nothing.
 * <p>
 * Like {@link Fumbling}, it draws from a generator of its own, so it never changes which numbers decide the balls. For a
 * bowler with nothing but a stock ball it draws nothing at all.
 */
public final class Variations {

    /** Mixed into a match's seed to give its variations a stream of their own (see {@link #forMatch}). */
    private static final long SALT = 0x474F4F474C59L;

    /** Where the draws come from, or {@code null} for bowlers who {@linkplain #never() never vary}. */
    private final Supplier<RandomGenerator> random;

    private Variations(Supplier<RandomGenerator> random) {
        this.random = random;
    }

    /**
     * Bowlers who bowl nothing but their stock ball, for a caller who hasn't chosen how they vary it.
     */
    public static Variations never() {
        return new Variations(null);
    }

    /**
     * For the app, which isn't seeded: each thread draws from its own {@link ThreadLocalRandom}.
     */
    public static Variations unseeded() {
        return new Variations(ThreadLocalRandom::current);
    }

    /**
     * For a seeded simulation. The generator isn't thread-safe, so it must only be used for one innings at a time.
     */
    public static Variations seeded(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        return new Variations(() -> random);
    }

    /**
     * For a seeded match: a generator worked out from the match's seed alone, as {@link Fumbling#forMatch} is and for
     * the same reason, with a salt of its own.
     */
    public static Variations forMatch(long seed) {
        return seeded(new SplittableRandom(seed ^ SALT));
    }

    /**
     * @return how much the bowler feels like mixing up their next ball (see {@link Variety#whim()})
     */
    double whim(Player bowler) {
        return random == null || Variation.repertoire(bowler.bowlingAttributes()).isEmpty() ? 1
                : random.get().nextDouble();
    }

    /**
     * @param chance the chance that the batter picks it, which isn't asked about for a stock ball
     * @return the ball as the batter saw it, which is a stock ball from bowlers who never vary, whatever was planned
     */
    Variation faced(Variation.Kind kind, double chance) {
        return random == null || kind == Variation.Kind.STOCK ? Variation.STOCK
                : new Variation(kind, random.get().nextDouble() < chance);
    }
}
