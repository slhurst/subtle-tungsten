package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.function.Function;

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

    /**
     * Decides when the side batting in the next innings of a match will declare. The innings keeps the answer and
     * consults it after each over, as it's saved and restored without the captain.
     *
     * @param match       the match as it stands before that innings starts
     * @param battingTeam the side about to bat
     * @return whether the side should declare, given the overs bowled in its innings so far
     */
    Function<ImmutableList<Over>, Boolean> declare(Match match, Team battingTeam);

    /**
     * As {@link #declare(Match, Team)}, for an innings played on its own, as in the batch simulator, where there's no
     * match around it.
     */
    Function<ImmutableList<Over>, Boolean> declare(MatchType type);

    /**
     * Decides whether to bat first, having won the toss.
     *
     * @param match the match before a ball has been bowled, so its pitch is as fresh as it will ever be
     */
    boolean batFirst(Match match);

    /**
     * Decides, over by over, when the side bowling in the innings has taken a new ball, and so which ball it will
     * bowl the next over with. It's worked out again from the overs bowled each time, so nothing extra needs saving.
     */
    NewBallRule.BallInUse takeNewBall(Innings innings);
}
