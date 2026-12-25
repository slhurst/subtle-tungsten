package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.DayNight;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.NewBallCalls;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.List;
import java.util.Objects;

/**
 * When the fielding captain takes a new ball in a Test. Once one is due, the captain keeps the old ball while it's
 * still taking wickets, as one reversing or turning may, and takes the new one after a few overs without a wicket,
 * or to finish off the tail, and in any case before the old one gets much older. Where the ball's wear counts (see
 * {@code BallWear}), a new ball helps the batters score and spinners grip an old one better, so the captain also keeps
 * the old ball while the spinners are on top (see {@link #spinnersOnTop}). In a day-night match the new ball is best
 * bowled under the lights, so one due shortly before them is kept for them, and one due in them is taken at once (see
 * {@link UnderLights#newBall}). It's worked out from the overs bowled, so
 * nothing extra needs saving, and it draws no random numbers. Other formats have no choice to make.
 * <p>
 * A side that makes its own calls, as the user's does, has them kept on the innings ({@link NewBallCalls}), and the
 * rule only {@linkplain #advises advises} it.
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

    /**
     * Where the ball's wear counts, the old ball is kept while a spinner has taken a wicket within this many overs. A
     * spinner's wicket says the old ball is gripping, which a new one wouldn't, so it counts for longer than a
     * seamer's.
     */
    static final int SPIN_OVERS_WITHOUT_A_WICKET = 12;

    /**
     * Where the ball's wear counts, the old ball is kept while spinners have bowled at least {@link #SPIN_HOLDING_OVERS}
     * of this many latest overs ...
     */
    static final int HOLDING_WINDOW = 6;

    /**
     * ... of the {@link #HOLDING_WINDOW} ...
     */
    static final int SPIN_HOLDING_OVERS = 4;

    /**
     * ... for no more than this many runs an over between them, which a new ball, racing off the bat, would end.
     */
    static final double HOLDING_RUN_RATE = 2.5;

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
        return new Following().ballFor(innings);
    }

    /**
     * As {@link #ballFor(Innings)}, for a captain who may miss the rule's call (see {@link Judgement}), going by the
     * side's own calls for the overs it has made them for (see {@link Innings#getNewBallCalls()}).
     *
     * @param wearCounts whether the ball's wear counts (see {@code BallWear}), and so whether the captain weighs the
     *                   spinners as well
     */
    public static BallInUse ballFor(Innings innings, Judgement judgement, boolean wearCounts) {
        return new Following().ballFor(innings, judgement, wearCounts);
    }

    /**
     * @return whether a new ball due now is one the rule would keep for the lights of a day-night match, which will soon
     * be on
     */
    public static boolean waitsForLights(Innings innings) {
        return UnderLights.newBall(innings.getDayNight(), innings.getOvers().size()) == UnderLights.NewBall.WAIT;
    }

    /**
     * Whether the rule would take a new ball for the next over, with the ball in use, as the computer's captain
     * advises a side that makes its own calls. It goes by the rule's own judgement, never missed, with the ball's
     * wear counting.
     *
     * @param ball the ball in use, as {@link Following#ballFor(Innings, Judgement, boolean)} gives it
     */
    public static boolean advises(Innings innings, BallInUse ball) {
        List<Over> overs = innings.getOvers();
        int bowled = overs.size();
        if (!innings.getMatchType().isMultiDay() || ball.age() < MatchType.OVERS_PER_TEST_BALL) {
            return false;
        }
        int wickets = 0;
        int lastWicketOver = 0;
        for (int i = 0; i < bowled; i++) {
            for (BallResult each : overs.get(i).ballResults()) {
                if (each.wicket()) {
                    wickets++;
                    lastWicketOver = bowlerCredit(each) ? i + 1 : lastWicketOver;
                }
            }
        }
        return takes(overs, bowled, ball.age(), wickets, lastWicketOver, true, innings.getDayNight());
    }

    /**
     * @return whether the rule takes a new ball after the over {@code bowled}, before any captain misses its call
     */
    private static boolean takes(List<Over> overs, int bowled, int age, int wickets, int lastWicketOver,
                                 boolean wearCounts, DayNight dayNight) {
        boolean due = age >= MatchType.OVERS_PER_TEST_BALL;
        if (!due || wickets >= TAIL_WICKETS_DOWN || age >= OLDEST_BALL) {
            return due;
        }
        UnderLights.NewBall evening = UnderLights.newBall(dayNight, bowled);
        if (evening != UnderLights.NewBall.AS_EVER) {
            return evening == UnderLights.NewBall.TAKE;
        }
        boolean stillWorking = lastWicketOver > 0 && bowled - lastWicketOver < OVERS_WITHOUT_A_WICKET;
        return !stillWorking && !(wearCounts && spinnersOnTop(overs, bowled));
    }

    /**
     * Whether the spinners are on top after the over {@code bowled}: one of them has taken a wicket in the last
     * {@link #SPIN_OVERS_WITHOUT_A_WICKET} overs, or between them they've bowled at least {@link #SPIN_HOLDING_OVERS}
     * of the last {@link #HOLDING_WINDOW} for no more than {@link #HOLDING_RUN_RATE} an over. A new ball would take
     * the grip away from them and race off the bat.
     */
    static boolean spinnersOnTop(List<Over> overs, int bowled) {
        int spinOvers = 0;
        int spinRuns = 0;
        for (int i = bowled - 1; i >= Math.max(0, bowled - SPIN_OVERS_WITHOUT_A_WICKET); i--) {
            Over over = overs.get(i);
            if (!over.bowler().bowlingAttributes().style().isSpin()) {
                continue;
            }
            for (BallResult ball : over.ballResults()) {
                if (ball.wicket() && bowlerCredit(ball)) {
                    return true;
                }
            }
            if (i >= bowled - HOLDING_WINDOW) {
                spinOvers++;
                for (BallResult ball : over.ballResults()) {
                    spinRuns += ball.runs();
                }
            }
        }
        return spinOvers >= SPIN_HOLDING_OVERS && spinRuns <= HOLDING_RUN_RATE * spinOvers;
    }

    /**
     * A run out says nothing about what the ball is doing.
     */
    private static boolean bowlerCredit(BallResult ball) {
        return ball.wicketType() == null || ball.wicketType().bowlerCredit;
    }

    /**
     * As {@link #ballFor(Innings)}, for a caller told the overs rather than given the innings, who so can't be told of a
     * day-night match's evenings.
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
        /** The side's own calls that the balls counted so far were taken by, if it made any. */
        private NewBallCalls calls;
        /** Whether the balls counted so far were taken with the ball's wear counting. */
        private boolean wearCounted;
        /** The evenings the balls counted so far were taken round, or {@code null} outside a day-night match. */
        private DayNight evenings;

        /**
         * @return as {@link NewBallRule#ballFor(Innings)}
         */
        public BallInUse ballFor(Innings innings) {
            return ballFor(innings.getMatchType(), innings.getOvers(), Judgement.RULEBOOK, null, false,
                    innings.getDayNight());
        }

        /**
         * @return as {@link NewBallRule#ballFor(Innings, Judgement, boolean)}
         */
        public BallInUse ballFor(Innings innings, Judgement judgement, boolean wearCounts) {
            return ballFor(innings.getMatchType(), innings.getOvers(), judgement, innings.getNewBallCalls(),
                    wearCounts, innings.getDayNight());
        }

        /**
         * @param overs the finished overs of the innings
         */
        BallInUse ballFor(MatchType type, List<Over> overs) {
            return ballFor(type, overs, Judgement.RULEBOOK, null, false, null);
        }

        private BallInUse ballFor(MatchType type, List<Over> overs, Judgement judgement, NewBallCalls sidesCalls,
                                  boolean wearCounts, DayNight dayNight) {
            if (!type.isMultiDay()) {
                return new BallInUse(type.ballAge(overs.size()), 0);
            }
            // The same innings with more overs bowled: the last one counted is still in its place. An innings keeps
            // its overs, so it's the very one; a caller that made them afresh would be answered rightly, from the start.
            // So would one whose captain judges otherwise, or whose side has made a call since, as their calls may
            // have been different all along
            boolean carriesOn = overs.size() >= counted && (counted == 0 || overs.get(counted - 1) == lastCounted)
                    && judgement.equals(judgedBy) && Objects.equals(sidesCalls, calls) && wearCounts == wearCounted
                    && Objects.equals(dayNight, evenings);
            if (!carriesOn) {
                counted = 0;
                takenAfter = 0;
                earlierBalls = 0;
                wickets = 0;
                runs = 0;
                lastWicketOver = 0;
                judgedBy = judgement;
                calls = sidesCalls;
                wearCounted = wearCounts;
                evenings = dayNight;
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
                    if (bowlerCredit(ball)) {
                        lastWicketOver = bowled;
                    }
                }
            }
            int age = bowled - takenAfter;
            boolean takes;
            if (calls != null && bowled <= calls.through()) {
                // The side's own call, which it may make whenever it chooses, as the Laws allow once one is due
                takes = calls.takenAfter(bowled);
            } else {
                takes = takes(overs, bowled, age, wickets, lastWicketOver, wearCounted, evenings);
                boolean due = age >= MatchType.OVERS_PER_TEST_BALL;
                // Only once one is due can the call be missed, and never so far that the ball is kept past the oldest
                // any captain keeps one. The rulebook's judgement is never asked, so a side without a captain is
                // spared working out the situation
                if (due && age < OLDEST_BALL && judgedBy != Judgement.RULEBOOK
                        && judgedBy.misses(overs.subList(0, bowled), runs, wickets)) {
                    takes = !takes;
                }
            }
            if (takes) {
                takenAfter = bowled;
                earlierBalls++;
            }
        }
    }
}
