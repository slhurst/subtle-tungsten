package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.engine.FollowOnRule;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;
import java.util.function.Function;

/**
 * The computer's captain, who makes a side's decisions. It's a role, shared by every side, which decides by the side's
 * own captain when it names one ({@code Team.captain}): how often that player misses a call is theirs (see
 * {@link Captaincy}).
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
     *
     * @param lead the runs the batting side is ahead in the match, counting this innings; negative if it's behind
     */
    void instructBatters(Innings innings, int lead);

    /**
     * As {@link #instructBatters(Innings, int)}, for an innings that's the first of its match, or played on its own,
     * where the side is ahead by what it has scored.
     */
    default void instructBatters(Innings innings) {
        instructBatters(innings, innings.getRuns());
    }

    /**
     * Sets the field of the side bowling in the innings, with {@link Innings#setField}, before an over and after each
     * wicket. A field set must keep to the fielding restrictions.
     *
     * @param current the over about to be bowled or in progress, which the innings needn't know of yet, with its
     *                bowler and the batter on strike
     * @param stage   what the captain can see of where the match has got to
     */
    void setField(Innings innings, PartOver current, MatchStage stage);

    /**
     * Decides who goes in next for the side batting, after a wicket has stopped the over. Only asked when there's a
     * real choice: more than one batter still to come in, and a ball left in the innings for them to face. Otherwise
     * the next in the order goes in without asking anyone.
     *
     * @param innings  the innings, whose finished overs don't include the one stopped
     * @param stopped  the over the wicket has stopped, with nobody on strike
     * @param workload the clock, which says how far off stumps is
     */
    Decision<Player> nextBatter(Innings innings, PartOver stopped, Workload workload);

    /**
     * Decides who replaces a batter concussed by the last ball of the over, for the side batting. Only asked when
     * there's a real choice: more than one reserve to bring on. Otherwise the one there is comes on without asking.
     *
     * @param stopped  the over the concussion has stopped, which the innings needn't know of yet
     * @param reserves who could come on, in the order the side's selectors would turn to them
     */
    Decision<Player> replaceConcussed(Innings innings, PartOver stopped, List<Player> reserves);

    /**
     * Decides whether to review the umpire's decision on an appeal, for the side that could review it.
     *
     * @param side       the side that could review it, the one the decision went against, whose captain makes the
     *                   call
     * @param appeal     the appeal, as the umpire gave it
     * @param left       the reviews the side has left, not counting any the appeal itself might cost
     * @param lastWicket whether the decision ends the side's innings, so there's nothing to save a review for
     * @param juncture   where the innings stands, with the appeal's ball bowled, for whether the captain misses the
     *                   call (see {@link Captaincy})
     * @return whether to review. A side with no reviews left never does, so isn't asked
     */
    Decision<Boolean> review(Team side, Appeal appeal, int left, boolean lastWicket, Captaincy.Juncture juncture);

    /**
     * Decides when the side batting in the next innings of a match will declare. The innings keeps the answer and
     * consults it after each over, as it's saved and restored without the captain. So the answer must be the same
     * function of the overs whenever it's made, for a restored innings to declare as the one saved would have.
     *
     * @param match       the match as it stands before that innings starts
     * @param battingTeam the side about to bat
     * @return whether the side should declare, given the overs bowled in its innings so far
     */
    Function<ImmutableList<Over>, Boolean> declare(Match match, Team battingTeam);

    /**
     * Decides whether the side forfeits its next innings, giving it up without batting to set up a result.
     *
     * @param match the match between innings
     * @param side  the side about to bat
     */
    default boolean forfeits(Match match, Team side) {
        return false;
    }

    /**
     * As {@link #declare(Match, Team)}, for an innings played on its own, as in the batch simulator, where there's no
     * match around it.
     */
    Function<ImmutableList<Over>, Boolean> declare(MatchType type);

    /**
     * Decides whether to bat first, having won the toss.
     *
     * @param match the match before a ball has been bowled, so its pitch is as fresh as it will ever be
     * @param side  the side that won it, which knows its own ground's pitches better than visitors do
     */
    boolean batFirst(Match match, Team side);

    /**
     * Decides whether to make the other side follow on, for the side that batted first.
     *
     * @param match a match in which it can ({@link Match#isFollowOnAvailable()}), with its second innings over
     * @return the call, with the reason for it
     */
    FollowOnRule.Judgement followOn(Match match);

    /**
     * @return a captain who decides as this one does, but as well as the computer plays at this difficulty. One whose
     * judgement doesn't vary with it is returned as it is
     */
    default Captain at(Difficulty difficulty) {
        return this;
    }

    /**
     * Decides, over by over, when the side bowling in the innings has taken a new ball, and so which ball it will
     * bowl the next over with. It's worked out again from the overs bowled each time, so nothing extra needs saving.
     */
    NewBallRule.BallInUse takeNewBall(Innings innings);

    /**
     * Chooses the roller for the side batting, before its innings or a day's play.
     *
     * @param match the match, with the innings about to start or go on as its latest, when a roller is on offer
     *              ({@link Match#isRollerOnOffer})
     */
    Roller chooseRoller(Match match);

    /**
     * Has the pitch rolled as this captain chooses, if a roller is on offer before the next over and none has been
     * chosen yet. Whoever plays a match calls it before each over, or before reading the pitch for it. Call it while
     * holding the latest innings' lock.
     */
    default void rollIfDue(Match match) {
        if (match.isRollerOnOffer() && match.getLatestInnings().getRollerForNextOver().isEmpty()) {
            match.getLatestInnings().roll(chooseRoller(match), match.oversElapsed());
        }
    }
}
