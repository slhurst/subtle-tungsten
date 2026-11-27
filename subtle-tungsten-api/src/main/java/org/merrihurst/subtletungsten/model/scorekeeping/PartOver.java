package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

/**
 * An over that has been started but not finished, e.g. because a wicket has fallen and the batting side is choosing
 * who goes in next.
 *
 * @param balls      the balls bowled so far, possibly all six if the wicket fell on the last ball
 * @param striker    who faces the next ball, or {@code null} if a new batter is needed on strike
 * @param nonStriker who is at the non-striker's end
 */
public record PartOver(Player bowler, ImmutableList<BallResult> balls, Player striker, Player nonStriker) {

    public static PartOver start(Player bowler, Player striker, Player nonStriker) {
        return new PartOver(bowler, ImmutableList.of(), striker, nonStriker);
    }

    public boolean needsBatter() {
        return striker == null;
    }

    public PartOver withStriker(Player striker) {
        return new PartOver(bowler, balls, striker, nonStriker);
    }
}
