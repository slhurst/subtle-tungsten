package org.merrihurst.subtletungsten.league.finance;

/**
 * A day's crowd.
 *
 * @param demand   how many wanted to come
 * @param crowd    how many got in
 * @param capacity how many could
 */
public record Attendance(int demand, int crowd, int capacity) {
    /**
     * @return the share of the seats that were filled
     */
    public double fill() {
        return capacity == 0 ? 0 : (double) crowd / capacity;
    }

    public boolean soldOut() {
        return capacity > 0 && demand >= capacity;
    }
}
