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
     * Takes a wicket: picks how (see {@link #getWicketType}) and, for a run out, how many runs were completed first
     * and which batter is out (see {@link #runOut}).
     */
    default BallResult wicket(RandomGenerator random, Player bowler, Player batter, BattingAggression aggression,
                              PitchAttributes pitch) {
        WicketType type = getWicketType(random, bowler, aggression, pitch);
        return type == RUN_OUT ? runOut(random, batter) : new BallResult(0, true, batter, type);
    }

    /**
     * A run out. Most come going for the first run, so with none completed, fewer after a single and a few going for
     * a third. About a third are the non-striker's: backing up too far, or the straight drive deflected onto the
     * stumps, as well as being sent back going for a run. The draws are made only for a run out, so a seeded
     * simulation draws the same numbers as before run outs were modelled until the first one.
     */
    static BallResult runOut(RandomGenerator random, Player batter) {
        int roll = random.nextInt(20);
        int runs = roll < 11 ? 0 : roll < 18 ? 1 : 2;
        return BallResult.runOut(runs, batter, random.nextInt(3) == 0);
    }

    /**
     * Picks how the batter got out, from a mix that depends on the bowler's style, the batter's approach and the pitch
     * (see {@link DismissalMix}). It draws once, out of 100, whatever the context, plus once more for the rare
     * dismissals, as it did before the mix depended on context, so seeded simulations draw the same numbers.
     */
    default WicketType getWicketType(RandomGenerator random, Player bowler, BattingAggression aggression,
                                     PitchAttributes pitch) {
        int indicator = random.nextInt(100);
        if (indicator >= DismissalMix.COMMON_ROLLS)
            return calculateRareDismissal(random);
        return DismissalMix.of(bowler.bowlingAttributes().style(), aggression, pitch).pick(indicator);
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
