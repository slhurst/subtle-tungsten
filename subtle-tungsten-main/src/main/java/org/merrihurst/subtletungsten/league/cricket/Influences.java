package org.merrihurst.subtletungsten.league.cricket;

/**
 * What a fixture has that the batch simulator's matches don't. With {@link #NONE}, and no injuries or carried
 * tiredness, a fixture is played exactly as {@code InningsSimulator} plays a match with the same seed.
 *
 * @param toss     whether a coin is tossed, and the winner chooses. Without it the home side bats first
 * @param weather  whether the weather is drawn, with its stoppages and the rain that can curtail or wash out a
 *                 limited-overs match. Without it the match is played in neutral weather
 * @param pitch    whether the pitch follows the ground's leaning. Without it, it's drawn as any match's is
 * @param followOn whether a side far enough ahead may make the other follow on, as its captain decides.
 *                 Without it none does
 */
public record Influences(boolean toss, boolean weather, boolean pitch, boolean followOn) {
    public static final Influences ALL = new Influences(true, true, true, true);
    public static final Influences NONE = new Influences(false, false, false, false);
}
