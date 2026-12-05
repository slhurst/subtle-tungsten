package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.merrihurst.subtletungsten.engine.ball.BallOdds.NEUTRAL_EDGE;

@Component
@Profile("probabilityBased")
public class ProbabilityBasedBallCalculator implements BallCalculator {
    private final RandomGenerator random;

    public ProbabilityBasedBallCalculator() {
        this.random = RandomGenerator.getDefault();
    }

    public ProbabilityBasedBallCalculator(long seed) {
        this.random = RandomGeneratorFactory.getDefault().create(seed);
    }

    /**
     * Only overall ratings count here, so the batter's overall rating decides how well they attack or defend.
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                  PitchAttributes pitch, int ballsFaced) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, ballsFaced, 0, 0,
                FieldingAttributes.AVERAGE_RATING);
    }

    /**
     * The ball's age and the bowler's tiredness don't count here, but the keeper still decides how many byes get
     * through, and the format still shapes how wickets fall (see {@link DismissalMix}).
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, int ballsFaced, int ballAge, double fatigue, int keeping) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, BatterState.faced(ballsFaced), ballAge,
                fatigue, keeping);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, batterState, ballAge, fatigue, keeping,
                Pressure.NONE);
    }

    /**
     * Like the attribute-based calculator, it allows for how set, tired and nervous the batter is, and for the
     * pressure on the batting side.
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, BatterState batterState, int ballAge, double fatigue,
                                    int keeping, Pressure pressure) {
        BallOdds odds = BallOdds.of(matchType);

        // Positive when the batter is better than the bowler, relative to an average match-up
        int edge = batter.battingAttributes().overallRating() + batter.form()
                - bowler.bowlingAttributes().overallRating() - bowler.form() - NEUTRAL_EDGE;

        BallOdds.Approach approach = odds.underPressure(odds.whenFaced(
                BallOdds.Approach.of(aggression, batter.battingAttributes().overallRating()), batterState), pressure);

        Extra extra = odds.extra(random, bowler.bowlingAttributes().style(), keeping);
        if (extra != null) {
            return odds.extraBall(random, extra, batter, edge, approach);
        }
        if (odds.wicket(random, edge, approach)) {
            return wicket(random, bowler, batter, aggression, pitch, matchType,
                    AttributeBasedBallCalculator.NEW_BALL_OVERS);
        }
        return new BallResult(odds.runs(random, edge, approach), false, batter, null);
    }
}
