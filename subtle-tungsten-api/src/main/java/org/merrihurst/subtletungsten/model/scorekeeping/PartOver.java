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
