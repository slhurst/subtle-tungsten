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
        return new Following().ballFor(type, overs);
    }

    /**
     * The balls an innings has used so far, which more overs can be added to. Whoever plays a whole innings over by
     * over on one thread asks through one of these, as the rule otherwise goes through every ball of the innings each
     * time, several times an over. It answers exactly as {@link NewBallRule#ballFor(Innings)}, and isn't safe to share
     * between threads. Shown overs that don't carry on from the ones it has counted, it starts again from the first.
     */
    public static final class Following {
        private int counted;
        private Over lastCounted;
        private int takenAfter;
        private int earlierBalls;
        private int wickets;
        /** 0 until a wicket has fallen to the bowling. */
        private int lastWicketOver;

        /**
         * @return as {@link NewBallRule#ballFor(Innings)}
         */
        public BallInUse ballFor(Innings innings) {
            return ballFor(innings.getMatchType(), innings.getOvers());
        }

        /**
         * @param overs the finished overs of the innings
         */
        BallInUse ballFor(MatchType type, List<Over> overs) {
            if (!type.isMultiDay()) {
                return new BallInUse(type.ballAge(overs.size()), 0);
            }
            // The same innings with more overs bowled: the last one counted is still in its place. An innings keeps
            // its overs, so it's the very one; a caller that made them afresh would be answered rightly, from the start
            boolean carriesOn = overs.size() >= counted && (counted == 0 || overs.get(counted - 1) == lastCounted);
            if (!carriesOn) {
                counted = 0;
                takenAfter = 0;
                earlierBalls = 0;
                wickets = 0;
                lastWicketOver = 0;
            }
            while (counted < overs.size()) {
                lastCounted = overs.get(counted);
                count(lastCounted, ++counted);
            }
            return new BallInUse(counted - takenAfter, earlierBalls);
        }

        /**
         * @param bowled which over of the innings it was, counting from 1
         */
        private void count(Over over, int bowled) {
            List<BallResult> balls = over.ballResults();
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
    }
}
