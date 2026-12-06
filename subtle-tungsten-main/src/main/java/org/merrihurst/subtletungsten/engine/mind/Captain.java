package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

/**
 * The computer's captain, who makes a side's decisions. It's a role rather than one of the players, so it decides
 * the same way whoever is in the XI; giving a player the role, with their own way of deciding, can come later.
 * <p>
 * Implementations must keep to these, as one captain is shared by every request and match:
 * <ul>
 *     <li>Keep no hold on the innings it's given, as a {@code Match} mustn't outlive a request.</li>
 *     <li>Give the same answer when asked again about the same innings, as the same decision can be asked for more
 *     than once: {@code InningsView} asks who would bowl to suggest a bowler, and so does the next over.</li>
 *     <li>Draw no numbers from the ball calculator's generator, so it never changes which numbers decide the
 *     balls. A captain that needs chance needs a generator of its own, as {@code Fielding} has.</li>
 * </ul>
 */
public interface Captain {

    /**
     * Chooses who bowls the next over, for the side bowling in the innings.
     *
     * @param stage what the captain can see of where the match has got to; never the pitch itself
     */
    Player chooseBowler(Innings innings, MatchStage stage);

    /**
     * Tells the side batting in the innings how to play the next over.
     */
    void instructBatters(Innings innings);
}
