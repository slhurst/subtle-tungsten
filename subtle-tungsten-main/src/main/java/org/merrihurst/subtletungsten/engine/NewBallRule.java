package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.List;

/**
 * When the fielding captain takes a new ball in a Test. Once one is due, the captain keeps the old ball while it's
 * still taking wickets, as one reversing or turning may, and takes the new one after a few overs without a wicket,
 * or to finish off the tail, and in any case before the old one gets much older. It's worked out from the overs bowled,
 * so nothing extra needs saving, and it draws no random numbers. Other formats have no choice to make.
 */
public final class NewBallRule {

    /**
     * The old ball is kept while the bowlers have taken a wicket within this many overs.
     */
    static final int OVERS_WITHOUT_A_WICKET = 6;

    /**
     * With this many wickets down, the new ball is taken as soon as it's due, to finish off the tail.
     */
    static final int TAIL_WICKETS_DOWN = 7;

    /**
     * No captain keeps a ball longer than this, in overs.
     */
    static final int OLDEST_BALL = 100;

    private NewBallRule() {
    }

    /**
     * @param age          how many overs old the ball is
     * @param earlierBalls how many balls the innings used before this one; always 0 outside a Test
     */
    public record BallInUse(int age, int earlierBalls) {
    }

    /**
     * @return the ball for the over to come, or the one in progress. Only finished overs count, as a ball is only
     * changed between overs
     */
    public static BallInUse ballFor(Innings innings) {
        return ballFor(innings.getMatchType(), innings.getOvers());
    }

    /**
     * As {@link #ballFor(Innings)}, for the bowling captain, who is told the overs rather than given the innings.
     *
     * @param overs the finished overs of the innings
     */
    static BallInUse ballFor(MatchType type, List<Over> overs) {
        if (!type.isMultiDay()) {
            return new BallInUse(type.ballAge(overs.size()), 0);
        }
        int takenAfter = 0;
        int earlierBalls = 0;
        int wickets = 0;
        // 0 until a wicket has fallen to the bowling
        int lastWicketOver = 0;
        for (int bowled = 1; bowled <= overs.size(); bowled++) {
            // By index, as every ball of the innings is gone through here several times an over
            List<BallResult> balls = overs.get(bowled - 1).ballResults();
            for (int i = 0; i < balls.size(); i++) {
                BallResult ball = balls.get(i);
                if (ball.wicket()) {
                    wickets++;
                    // A run out says nothing about what the ball is doing
                    if (ball.wicketType() == null || ball.wicketType().bowlerCredit) {
                        lastWicketOver = bowled;
                    }
                }
            }
            int age = bowled - takenAfter;
            boolean stillWorking = lastWicketOver > 0 && bowled - lastWicketOver < OVERS_WITHOUT_A_WICKET;
            if (age >= MatchType.OVERS_PER_TEST_BALL
                    && (!stillWorking || wickets >= TAIL_WICKETS_DOWN || age >= OLDEST_BALL)) {
                takenAfter = bowled;
                earlierBalls++;
            }
        }
        return new BallInUse(overs.size() - takenAfter, earlierBalls);
    }
}
