package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.random.RandomGenerator;

import static org.merrihurst.subtletungsten.model.WicketType.*;

public interface BallCalculator {
    /**
     * Decides what happens off one delivery. It may be a wide or a no-ball, which {@code OverCalculator} has bowled
     * again; calculators that don't model extras never return one.
     *
     * @param aggression how the batter has been told to play. Calculators that don't model aggression ignore it
     * @param pitch      how the pitch is playing. Calculators that don't model the pitch ignore it
     * @param ballsFaced how many balls the batter has already faced this innings, so how set they are. Calculators
     *                   that don't model getting set ignore it
     */
    BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                             PitchAttributes pitch, int ballsFaced);

    /**
     * Decides what happens off one ball, given the ball's age and how tired the bowler is. Calculators that don't
     * model the ball or fatigue ignore them, which is what this default does.
     *
     * @param ballAge how many overs old the ball is (see {@link MatchType#ballAge})
     * @param fatigue the bowling rating points the bowler has lost to tiredness
     */
    default BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                     PitchAttributes pitch, int ballsFaced, int ballAge, double fatigue) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, ballsFaced);
    }

    /**
     * Decides what happens off one ball, given also how good the wicketkeeper is. Calculators that don't model byes
     * ignore the keeper, which is what this default does.
     *
     * @param keeping the wicketkeeper's keeping rating (see {@link FieldingAttributes#keeping()}), or
     *                {@link FieldingAttributes#AVERAGE_RATING} if there isn't one
     */
    default BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                     PitchAttributes pitch, int ballsFaced, int ballAge, double fatigue, int keeping) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, ballsFaced, ballAge, fatigue);
    }

    /**
     * Decides what happens off one ball, given where the batter's innings has got to: as well as how set they are,
     * how long they've batted, whether a break has unsettled them and how near a milestone they are. Calculators that
     * only model getting set go by the balls faced, which is what this default does.
     *
     * @param batterState the striker's balls faced, balls faced since the last break and runs
     */
    default BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                     PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                     int keeping) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState.ballsFaced(), ballAge, fatigue,
                keeping);
    }

    /**
     * Decides what happens off one ball, given also the pressure the batting side is under. Calculators that don't
     * model pressure ignore it, which is what this default does.
     *
     * @param pressure the dot balls in a row and the length of the partnership up to this ball
     */
    default BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                     PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                     int keeping, Pressure pressure) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping);
    }

    /**
     * Decides what happens off one ball, given also the weather. Calculators that don't model the weather ignore it,
     * which is what this default does.
     *
     * @param weather the weather the ball is bowled in; {@link Weather#NEUTRAL} makes no difference to any calculator
     */
    default BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                     PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                     int keeping, Pressure pressure, Weather weather) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure);
    }

    /**
     * Decides what happens off one ball, given also the phase of the innings, which sets the field. Calculators that
     * don't model fielding restrictions ignore it, which is what this default does.
     *
     * @param phase the phase of the innings the ball is bowled in (see {@link InningsPhase#of})
     */
    default BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                     PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                     int keeping, Pressure pressure, Weather weather, InningsPhase phase) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                pressure, weather);
    }

    /**
     * Takes a wicket as in a Test with a ball {@link AttributeBasedBallCalculator#NEW_BALL_OVERS} overs old, which
     * leaves the mix as it was before the format and the ball counted, for calculators that don't model them.
     */
    default BallResult wicket(RandomGenerator random, Player bowler, Player batter, BattingAggression aggression,
                              PitchAttributes pitch) {
        return wicket(random, bowler, batter, aggression, pitch, MatchType.TEST,
                AttributeBasedBallCalculator.NEW_BALL_OVERS);
    }

    /**
     * Takes a wicket: picks how (see {@link #getWicketType}) and, for a run out, how many runs were completed first
     * and which batter is out (see {@link #drawRunOut}).
     *
     * @param ballAge how many overs old the ball is (see {@link MatchType#ballAge})
     */
    default BallResult wicket(RandomGenerator random, Player bowler, Player batter, BattingAggression aggression,
                              PitchAttributes pitch, MatchType matchType, int ballAge) {
        WicketType type = getWicketType(random, bowler, aggression, pitch, matchType, ballAge);
        return type == RUN_OUT ? drawRunOut(random, batter) : new BallResult(0, true, batter, type);
    }

    /** Rolls out of {@link #RUN_OUT_ROLLS} below which a run out comes with no runs completed: 11, or 55%. */
    int NO_RUNS_ROLLS = 11;

    /** Rolls below which a run out comes after at most one run: 18, so 35% after a single and 10% after two. */
    int ONE_RUN_ROLLS = 18;

    /** What the runs completed before a run out are drawn out of. */
    int RUN_OUT_ROLLS = 20;

    /** One run out in this many is the non-striker's. */
    int NON_STRIKER_ONE_IN = 3;

    /**
     * A run out. Most come going for the first run, so with none completed, fewer after a single and a few going for
     * a third. About a third are the non-striker's: backing up too far, or the straight drive deflected onto the
     * stumps, as well as being sent back going for a run. The draws are made only for a run out, so a seeded
     * simulation draws the same numbers as before run outs were modelled until the first one.
     */
    static BallResult drawRunOut(RandomGenerator random, Player batter) {
        int roll = random.nextInt(RUN_OUT_ROLLS);
        int runs = roll < NO_RUNS_ROLLS ? 0 : roll < ONE_RUN_ROLLS ? 1 : 2;
        return BallResult.runOut(runs, batter, random.nextInt(NON_STRIKER_ONE_IN) == 0);
    }

    /**
     * Picks how the batter got out as in a Test with a ball {@link AttributeBasedBallCalculator#NEW_BALL_OVERS} overs
     * old (see {@link #wicket(RandomGenerator, Player, Player, BattingAggression, PitchAttributes)}).
     */
    default WicketType getWicketType(RandomGenerator random, Player bowler, BattingAggression aggression,
                                     PitchAttributes pitch) {
        return getWicketType(random, bowler, aggression, pitch, MatchType.TEST,
                AttributeBasedBallCalculator.NEW_BALL_OVERS);
    }

    /**
     * Picks how the batter got out, from a mix that depends on the bowler's style, the batter's approach, the format,
     * the pitch and the ball (see {@link DismissalMix}). It draws once, out of 100, whatever the context, plus once
     * more for the rare dismissals, as it did before the mix depended on context, so the context only changes which
     * dismissal a roll gives, never how many numbers are drawn.
     */
    default WicketType getWicketType(RandomGenerator random, Player bowler, BattingAggression aggression,
                                     PitchAttributes pitch, MatchType matchType, int ballAge) {
        int indicator = random.nextInt(100);
        if (indicator >= DismissalMix.COMMON_ROLLS)
            return calculateRareDismissal(random);
        return DismissalMix.of(bowler.bowlingAttributes().style(), aggression, pitch, matchType, ballAge)
                .pick(indicator);
    }

    default WicketType calculateRareDismissal(RandomGenerator random) {
        int indicator = random.nextInt(100);
        if (indicator < 87)
            return HIT_WICKET;
        else if (indicator < 97)
            return OBSTRUCTING_THE_FIELD;
        else if (indicator < 98)
            return RETIRED_OUT;
        else if (indicator < 99)
            return HIT_THE_BALL_TWICE;
        else
            return TIMED_OUT;
    }
}
