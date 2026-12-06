package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

/**
 * An over that has been started but not finished, e.g. because a wicket has fallen and the batting side is choosing
 * who goes in next.
 *
 * @param balls      the balls bowled so far, wides and no-balls included, possibly all six legal ones if the wicket
 *                   fell on the last ball
 * @param striker    who faces the next ball, or {@code null} if a new batter is needed on strike
 * @param nonStriker who is at the non-striker's end, or {@code null} if a new batter is needed there, as after the
 *                   non-striker is run out, or the striker is run out once the batters have crossed
 */
public record PartOver(Player bowler, ImmutableList<BallResult> balls, Player striker, Player nonStriker) {

    public static PartOver start(Player bowler, Player striker, Player nonStriker) {
        return new PartOver(bowler, ImmutableList.of(), striker, nonStriker);
    }

    /**
     * @return whether the over has stopped for a side to decide whether to review its last ball
     */
    public boolean awaitingReview() {
        return !balls.isEmpty() && balls.getLast().awaitingReview();
    }

    /**
     * Settles the review the over is waiting on. A batter reprieved goes back on strike; one now out leaves it empty.
     *
     * @param review whether the side asks for a review
     * @throws IllegalStateException if the over isn't {@linkplain #awaitingReview() waiting for one}
     */
    public PartOver decideReview(boolean review) {
        if (!awaitingReview()) {
            throw new IllegalStateException("There's nothing to review");
        }
        BallResult before = balls.getLast();
        BallResult after = before.decideReview(review);
        ImmutableList<BallResult> decided = ImmutableList.<BallResult>builder()
                .addAll(balls.subList(0, balls.size() - 1))
                .add(after)
                .build();
        // An appealed ball scores nothing, so its batter was on strike and the batters haven't crossed
        Player onStrike = before.wicket() == after.wicket() ? striker : after.wicket() ? null : after.batter();
        return new PartOver(bowler, decided, onStrike, nonStriker);
    }

    /**
     * @return whether a wicket has left one end empty, waiting for the next batter
     */
    public boolean needsBatter() {
        return striker == null || nonStriker == null;
    }

    /**
     * @return how many of the balls count towards the over, leaving out wides and no-balls
     */
    public int legalBalls() {
        return Over.legalBalls(balls);
    }

    /**
     * @return the part-over with the new batter at whichever end is empty
     */
    public PartOver withNewBatter(Player batter) {
        if (striker == null) {
            return new PartOver(bowler, balls, batter, nonStriker);
        }
        if (nonStriker == null) {
            return new PartOver(bowler, balls, striker, batter);
        }
        throw new IllegalStateException("Both batters are already in");
    }
}
