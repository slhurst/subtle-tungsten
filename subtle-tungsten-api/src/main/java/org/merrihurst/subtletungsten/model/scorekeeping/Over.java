package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;

/**
 * @param ballResults        every delivery, including wides and no-balls, so an over can have more than six
 * @param nextOverStriker    who is on strike at the start of the next over. If the side is all out, this or
 *                           {@code nextOverNonStriker} is {@code null}, whichever end the last batter out left empty
 * @param nextOverNonStriker who is at the non-striker's end at the start of the next over
 */
public record Over(Player bowler, ImmutableList<BallResult> ballResults, Player nextOverStriker, Player nextOverNonStriker) {

    /**
     * @return how many of the balls count towards the over, leaving out wides and no-balls
     */
    public int legalBalls() {
        return legalBalls(ballResults);
    }

    /**
     * @return how many of the balls count towards an over, leaving out wides and no-balls
     */
    public static int legalBalls(List<BallResult> balls) {
        int legal = 0;
        for (int i = 0; i < balls.size(); i++) {
            legal += balls.get(i).isLegal() ? 1 : 0;
        }
        return legal;
    }
}
