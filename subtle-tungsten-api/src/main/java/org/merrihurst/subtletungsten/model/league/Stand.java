package org.merrihurst.subtletungsten.model.league;

/**
 * One of a ground's stands.
 *
 * @param capacity how many it holds
 */
public record Stand(String name, int capacity) {
    public Stand {
        if (capacity < 0) {
            throw new IllegalArgumentException("A stand can't hold " + capacity);
        }
    }
}
