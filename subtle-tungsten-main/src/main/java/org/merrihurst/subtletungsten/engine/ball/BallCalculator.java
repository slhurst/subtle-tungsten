package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.random.RandomGenerator;

import static org.merrihurst.subtletungsten.model.WicketType.*;

public interface BallCalculator {
    /**
     * Decides what happens off one delivery. It may be a wide or a no-ball, which {@code OverCalculator} has bowled
     * again; calculators that don't model extras never return one. Calculators ignore whatever parts of the delivery
     * they don't model.
     */
    BallResult calculateBall(Delivery delivery);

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
        return wicket(random, bowler, batter, aggression, pitch, matchType, ballAge, 1);
    }

    /**
     * Like {@link #wicket(RandomGenerator, Player, Player, BattingAggression, PitchAttributes, MatchType, int)}, for a
     * batter whose running makes them more or less likely than usual to be run out.
     *
     * @param runOutRisk how many times as likely as usual (see {@link BallOdds#runOutRisk})
     */
    default BallResult wicket(RandomGenerator random, Player bowler, Player batter, BattingAggression aggression,
                              PitchAttributes pitch, MatchType matchType, int ballAge, double runOutRisk) {
        WicketType type = getWicketType(random, bowler, aggression, pitch, matchType, ballAge, runOutRisk);
        return type == RUN_OUT ? drawRunOut(random, batter) : new BallResult(0, true, batter, type);
    }

    /**
     * Like {@link #wicket(RandomGenerator, Player, Player, BattingAggression, PitchAttributes, MatchType, int, double)},
     * for a caller that has already worked out the mix, run outs and all. It makes the same draws.
     */
    default BallResult wicket(RandomGenerator random, Player batter, DismissalMix mix) {
        WicketType type = getWicketType(random, mix);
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
        return getWicketType(random, bowler, aggression, pitch, matchType, ballAge, 1);
    }

    /**
     * Like {@link #getWicketType(RandomGenerator, Player, BattingAggression, PitchAttributes, MatchType, int)}, with
     * the run outs scaled for the batter's running (see {@link DismissalMix#withRunOuts}).
     */
    default WicketType getWicketType(RandomGenerator random, Player bowler, BattingAggression aggression,
                                     PitchAttributes pitch, MatchType matchType, int ballAge, double runOutRisk) {
        return getWicketType(random, DismissalMix.of(bowler.bowlingAttributes().style(), aggression, pitch, matchType,
                ballAge).withRunOuts(runOutRisk));
    }

    /**
     * Picks how the batter got out from a mix already worked out.
     */
    default WicketType getWicketType(RandomGenerator random, DismissalMix mix) {
        int indicator = random.nextInt(100);
        if (indicator >= DismissalMix.COMMON_ROLLS)
            return calculateRareDismissal(random);
        return mix.pick(indicator);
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
