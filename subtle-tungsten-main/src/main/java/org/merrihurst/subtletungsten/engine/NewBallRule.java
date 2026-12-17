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
     * Whether the captain of the side bowling misses the rule's call on the new ball after an over, once one is due:
     * taking it while the old one is still working, or keeping the old one when the rule would take the new. It's
     * the captain's, not the rule's, so the rule asks it only for its answer, and it must give the same answer when
     * asked again about the same overs, as the call is worked out again from the start whenever the innings is read
     * afresh.
     * <p>
     * Whoever follows an innings with a {@link Following} starts again if shown a judgement not equal to the last, so
     * one that differs must not be equal.
     */
    @FunctionalInterface
    public interface Judgement {
        /**
         * The rule's own call, never missed, as every side without a captain makes it.
         */
        Judgement RULEBOOK = (_, _, _) -> false;

        /**
         * @param overs   the overs bowled when the call is made, after the last of them
         * @param runs    the runs scored in them
         * @param wickets the wickets that have fallen in them
         * @return whether the call is missed
         */
        boolean misses(List<Over> overs, int runs, int wickets);
    }

    /**
     * @return the ball for the over to come, or the one in progress. Only finished overs count, as a ball is only
     * changed between overs
     */
    public static BallInUse ballFor(Innings innings) {
        return ballFor(innings.getMatchType(), innings.getOvers());
    }

    /**
     * As {@link #ballFor(Innings)}, for a captain who may miss the rule's call (see {@link Judgement}).
     */
    public static BallInUse ballFor(Innings innings, Judgement judgement) {
        return new Following().ballFor(innings.getMatchType(), innings.getOvers(), judgement);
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
        private int runs;
        /** 0 until a wicket has fallen to the bowling. */
        private int lastWicketOver;
        /** Whose calls the balls counted so far were taken by. */
        private Judgement judgedBy = Judgement.RULEBOOK;

        /**
         * @return as {@link NewBallRule#ballFor(Innings)}
         */
        public BallInUse ballFor(Innings innings) {
            return ballFor(innings.getMatchType(), innings.getOvers());
        }

        /**
         * @return as {@link NewBallRule#ballFor(Innings, Judgement)}
         */
        public BallInUse ballFor(Innings innings, Judgement judgement) {
            return ballFor(innings.getMatchType(), innings.getOvers(), judgement);
        }

        /**
         * @param overs the finished overs of the innings
         */
        BallInUse ballFor(MatchType type, List<Over> overs) {
            return ballFor(type, overs, Judgement.RULEBOOK);
        }

        private BallInUse ballFor(MatchType type, List<Over> overs, Judgement judgement) {
            if (!type.isMultiDay()) {
                return new BallInUse(type.ballAge(overs.size()), 0);
            }
            // The same innings with more overs bowled: the last one counted is still in its place. An innings keeps
            // its overs, so it's the very one; a caller that made them afresh would be answered rightly, from the start.
            // So would one whose captain judges otherwise, as their calls may have been different all along
            boolean carriesOn = overs.size() >= counted && (counted == 0 || overs.get(counted - 1) == lastCounted)
                    && judgement.equals(judgedBy);
            if (!carriesOn) {
                counted = 0;
                takenAfter = 0;
                earlierBalls = 0;
                wickets = 0;
                runs = 0;
                lastWicketOver = 0;
                judgedBy = judgement;
            }
            while (counted < overs.size()) {
                lastCounted = overs.get(counted);
                count(overs, ++counted);
            }
            return new BallInUse(counted - takenAfter, earlierBalls);
        }

        /**
         * @param overs  the overs of the innings, of which the one counted is the last bowled
         * @param bowled which over of the innings it was, counting from 1
         */
        private void count(List<Over> overs, int bowled) {
            List<BallResult> balls = overs.get(bowled - 1).ballResults();
            for (int i = 0; i < balls.size(); i++) {
                BallResult ball = balls.get(i);
                runs += ball.runs();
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
            boolean due = age >= MatchType.OVERS_PER_TEST_BALL;
            boolean takes = due && (!stillWorking || wickets >= TAIL_WICKETS_DOWN || age >= OLDEST_BALL);
            // Only once one is due can the call be missed, and never so far that the ball is kept past the oldest
            // any captain keeps one. The rulebook's judgement is never asked, so a side without a captain is spared
            // working out the situation
            if (due && age < OLDEST_BALL && judgedBy != Judgement.RULEBOOK
                    && judgedBy.misses(overs.subList(0, bowled), runs, wickets)) {
                takes = !takes;
            }
            if (takes) {
                takenAfter = bowled;
                earlierBalls++;
            }
        }
    }
}
