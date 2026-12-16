package org.merrihurst.subtletungsten.model;

/**
 * How often one bowler has got one batter out.
 *
 * @param times    the wickets of the batter's that the bowler has been credited with
 * @param atStumps how many of those were bowled or lbw, which tells the bowler how to get them again
 */
public record Dismissals(int times, int atStumps) {

    public static final Dismissals NONE = new Dismissals(0, 0);

    public Dismissals {
        if (atStumps < 0 || atStumps > times) {
            throw new IllegalArgumentException(atStumps + " of " + times + " dismissals were at the stumps");
        }
    }

    public Dismissals plus(Dismissals other) {
        return new Dismissals(times + other.times, atStumps + other.atStumps);
    }

    /**
     * @return whether the bowler has got the batter out often enough, and mostly enough bowled or lbw, to bowl at
     * their stumps. Once proves nothing
     */
    public boolean atTheStumps() {
        return times > 1 && atStumps * 2 >= times;
    }
}
