package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.api.dto.toclient.ReviewState;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;

/**
 * Describes the reviews in an innings for the user. It reads the mutable {@link Innings}, so call it while holding the
 * innings' lock.
 */
final class Reviews {

    private Reviews() {
    }

    /**
     * @param balls  the balls of the over just bowled, or bowled so far
     * @param bowler who bowled them, or {@code null} if there are none
     */
    static ReviewState of(Innings innings, List<BallResult> balls, Player bowler) {
        String decision = null;
        String feeling = null;
        PartOver partOver = innings.getPartOver();
        if (partOver != null && partOver.awaitingReview()) {
            BallResult ball = partOver.balls().getLast();
            Appeal appeal = ball.appeal();
            decision = appeal.givenOut()
                    ? ball.batter().name() + " is given out: " + Scorecard.dismissal(ball, partOver.bowler(), innings.getBowlingTeam())
                    : "Not out! The umpire turns down the appeal for " + appealedFor(appeal) + " against "
                    + ball.batter().name() + ", bowled by " + partOver.bowler().name();
            Player judge = appeal.givenOut() ? ball.batter()
                    : appeal.type() == WicketType.CAUGHT ? appeal.fielder() : partOver.bowler();
            feeling = judge.name() + " " + sureness(appeal.doubt());
        }
        String verdict = null;
        for (BallResult ball : balls) {
            Appeal appeal = ball.appeal();
            if (appeal != null && (appeal.status() == Appeal.Status.UPHELD
                    || appeal.status() == Appeal.Status.OVERTURNED)) {
                verdict = verdict(innings, ball, bowler);
            }
        }
        return new ReviewState(innings.reviewsLeft(Appeal.Side.BATTING), innings.reviewsLeft(Appeal.Side.BOWLING),
                decision, feeling, verdict);
    }

    static String appealedFor(Appeal appeal) {
        return appeal.type() == WicketType.LBW ? "lbw" : "a catch behind";
    }

    private static String sureness(int doubt) {
        if (doubt >= 80) {
            return "is certain the umpire has it wrong";
        }
        if (doubt >= 60) {
            return "thinks the umpire has it wrong";
        }
        return doubt >= 35 ? "isn't sure" : "thinks the umpire has it right";
    }

    private static String verdict(Innings innings, BallResult ball, Player bowler) {
        Appeal appeal = ball.appeal();
        String team = (appeal.reviewer() == Appeal.Side.BATTING ? innings.getBattingTeam() : innings.getBowlingTeam())
                .name();
        String result = appeal.status() == Appeal.Status.OVERTURNED ? "overturned" : "the decision stands";
        String batter = ball.wicket() ? ball.batter().name() + " is out, " + Scorecard.dismissal(ball, bowler, innings.getBowlingTeam())
                : ball.batter().name() + " is not out";
        return "Review by " + team + ": " + result + ". " + batter;
    }
}
