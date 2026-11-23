package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

/**
 * @param nextOverStriker    who is on strike at the start of the next over, or {@code null} if the side is all out
 * @param nextOverNonStriker who is at the non-striker's end at the start of the next over
 */
public record Over(Player bowler, ImmutableList<BallResult> ballResults, Player nextOverStriker, Player nextOverNonStriker) {
}
