package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

/**
 * The computer's captain, who makes a side's decisions. It's a role rather than one of the players, so it decides
 * the same way whoever is in the XI; giving a player the role, with their own way of deciding, can come later.
 * <p>
 * It reads the innings but keeps no hold on it, as a {@code Match} mustn't outlive a request. Like the rules it
 * follows, it draws no random numbers, so it never changes which numbers decide the balls.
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
