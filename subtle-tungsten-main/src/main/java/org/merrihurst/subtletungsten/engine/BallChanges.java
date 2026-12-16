package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.IntFunction;
import java.util.random.RandomGenerator;

/**
 * A ball knocked out of shape or lost in the crowd is replaced by the umpires with one of comparable wear from their
 * box. No two balls play alike, so the replacement may swing and seam as a newer ball would, or an older one, for as
 * long as it's in use: the rest of the innings, until a new ball is taken in a multi-day match, and in a 50-over
 * innings only for the overs bowled from its end.
 * <p>
 * A ball is changed between overs, as the ball's age only changes then. Whether it is after an over is drawn from a
 * generator of its own, seeded from the over itself: who bowled it, what each ball did and where it came in the
 * innings. So it never draws from the ball calculator's stream, nothing about it needs saving, and the app, which
 * works out the ball from the whole innings on each request, finds the same changes every time, just as a simulator
 * playing on over by over does. Two overs that went exactly alike at the same point of an innings are changed alike,
 * which is too rare to matter.
 */
public final class BallChanges {

    /**
     * The chance that a red ball goes out of shape in an over, so that about a third of balls that last the 80 overs
     * to the next new ball are replaced, as the Dukes balls of the English summer often are.
     */
    static final double RED_OUT_OF_SHAPE_PER_OVER = 0.005;

    /**
     * The chance that a white ball goes out of shape in an over. A white ball is changed far less often for its shape:
     * it's in use for 20 or 25 overs, and is changed when it gets dirty instead, which plays as the ball it replaced.
     */
    static final double WHITE_OUT_OF_SHAPE_PER_OVER = 0.002;

    /**
     * The chance that a six is lost, in the stands, a river or a car park, and the ball has to be replaced.
     */
    static final double LOST_PER_SIX = 0.01;

    /**
     * The most overs older or newer than the ball it replaces that a replacement plays as, each as likely as the
     * others. The umpires choose one of comparable wear, but a ball's shine and seam can't be matched exactly, and a
     * replacement for a new ball can't be newer than new.
     */
    static final int MOST_AGE_CHANGE = 8;

    private BallChanges() {
    }

    /**
     * Why a ball was changed.
     */
    public enum Cause {
        OUT_OF_SHAPE("went out of shape"),
        LOST("was lost");

        private final String happened;

        Cause(String happened) {
            this.happened = happened;
        }

        /**
         * @return what happened to the ball, to follow "the ball", e.g. {@code "went out of shape"}
         */
        public String happened() {
            return happened;
        }
    }

    /**
     * A ball replaced after an over.
     *
     * @param ageChange how many overs older the replacement plays than the ball it replaced, or if negative how many
     *                  newer. It may be 0, a replacement that plays just as the old ball did
     */
    public record Change(Cause cause, int ageChange) {
    }

    /**
     * @param index which over of the innings it was, counting from 0
     * @return the change of ball made after the over, or {@code null} if the ball wasn't changed
     */
    public static Change after(Over over, int index, MatchType type) {
        List<BallResult> balls = over.ballResults();
        int sixes = 0;
        for (int i = 0; i < balls.size(); i++) {
            sixes += balls.get(i).batterRuns() == 6 ? 1 : 0;
        }
        double lost = 1 - Math.pow(1 - LOST_PER_SIX, sixes);
        double outOfShape = type.isMultiDay() ? RED_OUT_OF_SHAPE_PER_OVER : WHITE_OUT_OF_SHAPE_PER_OVER;
        RandomGenerator random = generator(over, index);
        double draw = random.nextDouble();
        if (draw >= lost + (1 - lost) * outOfShape) {
            return null;
        }
        return new Change(draw < lost ? Cause.LOST : Cause.OUT_OF_SHAPE,
                random.nextInt(-MOST_AGE_CHANGE, MOST_AGE_CHANGE + 1));
    }

    /**
     * How old the ball in use plays, once every change made to it since it was new is counted. A replacement is
     * matched to the ball as it then played, so the changes add up, and none can make it play newer than new.
     *
     * @param overs the finished overs of the innings
     * @param age   how many overs old the ball in use is (see {@link NewBallRule#ballFor})
     * @return how many overs old it plays as, which is {@code age} if it has never been changed
     */
    public static int ageInPlay(MatchType type, List<Over> overs, int age) {
        return ageInPlay(type, overs.size(), age, i -> after(overs.get(i), i, type));
    }

    /**
     * As {@link #ageInPlay(MatchType, List, int)}, given how many overs have been bowled and the change of ball made
     * after each of them, by its index, or {@code null} for none.
     */
    private static int ageInPlay(MatchType type, int bowled, int age, IntFunction<Change> changes) {
        // The overs bowled with the ball now in use: since it was taken in a multi-day match, every other one in a
        // 50-over innings, which has a ball at each end, and all of them in a T20
        int first = switch (type.tempo()) {
            case LONG -> Math.max(0, bowled - age);
            case ONE_DAY -> bowled % 2;
            case TWENTY20 -> 0;
        };
        int step = type.tempo() == MatchType.Tempo.ONE_DAY ? 2 : 1;
        int change = 0;
        for (int i = first; i < bowled; i += step) {
            Change after = changes.apply(i);
            if (after != null) {
                // How old the ball was when it was changed, which is as new as its replacement can play
                int ageThen = age - (bowled - 1 - i) / step;
                change = Math.max(change + after.ageChange(), -ageThen);
            }
        }
        return age + change;
    }

    /**
     * Follows an innings over by over, for a simulator that plays one on, so that the changes of ball after the overs
     * already bowled are worked out once rather than before every over: in a multi-day innings that's as many as the
     * 80 overs a ball lasts. It gives exactly what {@link BallChanges#ageInPlay} does.
     */
    public static final class Following {
        private MatchType counting;
        private final List<Change> changes = new ArrayList<>();
        private Over lastCounted;

        /**
         * @see BallChanges#ageInPlay
         */
        public int ageInPlay(MatchType type, List<Over> overs, int age) {
            int counted = changes.size();
            // The same overs with more added: the last one counted is still in its place. An innings only ever adds
            // overs, so the earlier ones are those counted too. Another innings' overs are other overs
            boolean carriesOn = type == counting && overs.size() >= counted
                    && (counted == 0 || overs.get(counted - 1) == lastCounted);
            if (!carriesOn) {
                counting = type;
                changes.clear();
            }
            for (int i = changes.size(); i < overs.size(); i++) {
                changes.add(after(overs.get(i), i, type));
            }
            lastCounted = overs.isEmpty() ? null : overs.getLast();
            return BallChanges.ageInPlay(type, overs.size(), age, changes::get);
        }
    }

    /**
     * A generator that depends on nothing but the over and its place in the innings. Strings' and enums' ordinals hash
     * the same in every run, so it's the same generator after a restart.
     */
    private static RandomGenerator generator(Over over, int index) {
        long seed = index;
        seed = seed * 31 + over.bowler().name().hashCode();
        List<BallResult> balls = over.ballResults();
        for (int i = 0; i < balls.size(); i++) {
            BallResult ball = balls.get(i);
            seed = seed * 31 + ball.batter().name().hashCode();
            seed = seed * 31 + ball.runs();
            seed = seed * 31 + (ball.wicket() ? 1 : 0);
            seed = seed * 31 + (ball.extra() == null ? 0 : ball.extra().ordinal() + 1);
        }
        return new SplittableRandom(seed);
    }
}
