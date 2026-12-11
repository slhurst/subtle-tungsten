package org.merrihurst.subtletungsten.league.world;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The few kinds of draw the generators make.
 */
final class Draws {

    private Draws() {
    }

    static <T> T pick(List<T> from, RandomGenerator random) {
        return from.get(random.nextInt(from.size()));
    }

    /**
     * @return a whole number from {@code low} to {@code high}, both included
     */
    static int between(int low, int high, RandomGenerator random) {
        return random.nextInt(low, high + 1);
    }

    /**
     * @return a normally distributed whole number
     */
    static int around(double mean, double deviation, RandomGenerator random) {
        return (int) Math.round(mean + deviation * random.nextGaussian());
    }
}
