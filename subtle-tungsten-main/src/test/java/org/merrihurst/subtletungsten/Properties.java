package org.merrihurst.subtletungsten;

import java.util.function.LongConsumer;

/**
 * Checks a property over many random cases, each made from a seed alone, so that any failure can be replayed. It's a
 * small stand-in for a property testing library; see {@code docs/property-tests.md} for why, and for what it lacks.
 * <p>
 * {@code -Dproperty.scale} multiplies how many cases each property tries, for a longer search, and {@code -Dproperty.seed}
 * tries just the one, to replay a failure.
 */
public final class Properties {

    private Properties() {
    }

    /**
     * @param tries    how many seeds to try, from 0, before any scaling
     * @param property fails by throwing
     * @throws AssertionError naming the first seed the property fails for
     */
    public static void forAll(int tries, LongConsumer property) {
        Long only = Long.getLong("property.seed");
        long first = only == null ? 0 : only;
        long last = only == null ? (long) tries * Math.max(1, Integer.getInteger("property.scale", 1)) : only + 1;
        for (long seed = first; seed < last; seed++) {
            try {
                property.accept(seed);
            } catch (Exception | AssertionError e) {
                throw new AssertionError("Failed for seed " + seed + " (replay with -Dproperty.seed=" + seed + "): "
                        + e, e);
            }
        }
    }
}
