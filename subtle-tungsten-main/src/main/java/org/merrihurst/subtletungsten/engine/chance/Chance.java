package org.merrihurst.subtletungsten.engine.chance;

/**
 * The chances of each result for the match's player team, which add up to one.
 *
 * @param win  that they win
 * @param draw that nobody does: a draw, a tie or no result
 * @param loss that they lose
 */
public record Chance(double win, double draw, double loss) {

    /**
     * @return how far the furthest moved of the three chances is from {@code other}'s
     */
    public double swingFrom(Chance other) {
        return Math.max(Math.abs(win - other.win), Math.max(Math.abs(draw - other.draw), Math.abs(loss - other.loss)));
    }
}
