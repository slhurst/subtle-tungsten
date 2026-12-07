package org.merrihurst.subtletungsten.engine.mind;

import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The minds of both sides in an innings.
 *
 * @param batting the side batting in the innings
 * @param bowling the side bowling in it
 */
public record MatchMinds(SideMinds batting, SideMinds bowling) {

    public MatchMinds {
        Objects.requireNonNull(batting, "batting");
        Objects.requireNonNull(bowling, "bowling");
    }

    /**
     * Builds both sides' minds from the scorecard, as the players would perceive the innings before its next ball.
     * Minds aren't saved, so this is how they're brought back at the start of each request. They keep no hold on the
     * innings, so can be used once its lock is released.
     * <p>
     * Each mind starts fresh and is shown every ball and break of the innings so far, including any over in progress,
     * so it reaches the same state that following the innings ball by ball would.
     *
     * @param stage          where the match has got to: its workload says how tired the bowlers are and when the
     *                       breaks fell
     * @param battingCaptain the captain of the side batting, who isn't on the scorecard
     * @param bowlingCaptain the captain of the side bowling
     */
    public static MatchMinds of(Innings innings, MatchStage stage, Captain battingCaptain, Captain bowlingCaptain) {
        Workload workload = stage.workload();
        List<Over> overs = innings.getOvers();
        // Only the side bowling in this innings can tire from it, and Workload only counts that side's overs
        SideMinds batting = new SideMinds(innings.getBattingTeam(), battingCaptain,
                p -> new PlayerMind(p, innings.getAggression(p), 0));
        SideMinds bowling = new SideMinds(innings.getBowlingTeam(), bowlingCaptain,
                p -> new PlayerMind(p, innings.getAggression(p), workload.ratingCost(p, overs)));
        MatchMinds minds = new MatchMinds(batting, bowling);

        List<List<BallResult>> balls = new ArrayList<>();
        overs.forEach(o -> balls.add(o.ballResults()));
        // The next over always has a slot, even before its first ball, so that a break straight after the latest
        // finished over still falls before the ball to come
        PartOver partOver = innings.getPartOver();
        balls.add(partOver != null ? partOver.balls() : List.of());
        int oversBeforeBreak = workload.oversBeforeLatestBreak(overs.size());
        for (int i = 0; i < balls.size(); i++) {
            // Only the latest break matters, as each one starts the count again. One before the first over is no
            // break for the batters, who haven't faced a ball yet
            if (i == oversBeforeBreak && i > 0) {
                minds.observeBreak();
            }
            balls.get(i).forEach(minds::observe);
        }
        return minds;
    }

    /**
     * @throws IllegalArgumentException if the player is in neither side's XI
     */
    public PlayerMind mind(Player player) {
        return batting.includes(player) ? batting.mind(player) : bowling.mind(player);
    }

    /**
     * Shows the ball to every player on both sides.
     */
    public void observe(BallResult ball) {
        batting.observe(ball);
        bowling.observe(ball);
    }

    /**
     * Tells every player on both sides that play has resumed after a break.
     */
    public void observeBreak() {
        batting.observeBreak();
        bowling.observeBreak();
    }
}
