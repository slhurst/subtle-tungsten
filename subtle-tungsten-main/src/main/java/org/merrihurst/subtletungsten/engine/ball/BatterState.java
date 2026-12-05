package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;

/**
 * Where a batter's innings has got to before the next ball, from which {@link BallOdds} judges how set, how tired and
 * how nervous they are. It's all counted from the scorecard, so no numbers are drawn for it.
 *
 * @param ballsFaced      the balls they've faced this innings, not counting wides
 * @param ballsSinceBreak the balls they've faced since play last resumed after a break, or since they came in if
 *                        that was later; never more than {@code ballsFaced}
 * @param runs            the runs they've scored this innings
 */
public record BatterState(int ballsFaced, int ballsSinceBreak, int runs) {

    /**
     * A batter yet to face a ball.
     */
    public static final BatterState NEW = new BatterState(0, 0, 0);

    public BatterState {
        if (ballsFaced < 0 || ballsSinceBreak < 0 || runs < 0) {
            throw new IllegalArgumentException("Balls and runs can't be negative");
        }
        if (ballsSinceBreak > ballsFaced) {
            throw new IllegalArgumentException("A batter can't have faced more balls since a break than in all");
        }
    }

    /**
     * For callers that only know how many balls the batter has faced: with no break and no runs, only getting set and
     * tiring count.
     */
    public static BatterState faced(int ballsFaced) {
        return new BatterState(ballsFaced, ballsFaced, 0);
    }

    /**
     * @return this state after the ball, if this batter is the one who faced it; breaks only fall between overs, so
     * there's never one to allow for
     */
    public BatterState after(BallResult ball) {
        int faced = ball.faced() ? 1 : 0;
        return new BatterState(ballsFaced + faced, ballsSinceBreak + faced, runs + ball.batterRuns());
    }

    /**
     * @return this state once play resumes after a break
     */
    public BatterState afterBreak() {
        return new BatterState(ballsFaced, 0, runs);
    }
}
