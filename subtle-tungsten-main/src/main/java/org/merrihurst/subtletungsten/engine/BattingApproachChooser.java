package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

/**
 * Chooses how the computer's batters play the next over, from the state of their innings: the score, the wickets
 * lost, the overs left and any target. Like {@link BowlerChooser}, it only sees what both captains can see.
 */
public interface BattingApproachChooser {

    /**
     * @param innings the innings the computer's side is batting in, which the chooser only reads
     * @return how every batter on the side should play the next over
     */
    BattingAggression choose(Innings innings);

    /**
     * Tells every batter on the side, not just the two at the crease, so that a batter who comes in part way through
     * the over plays the same way.
     */
    default void applyTo(Innings innings) {
        BattingAggression approach = choose(innings);
        innings.getBattingTeam().players().forEach(batter -> innings.setAggression(batter, approach));
    }
}
