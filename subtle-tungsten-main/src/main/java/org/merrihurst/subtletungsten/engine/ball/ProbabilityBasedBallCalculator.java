package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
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
     * Only overall ratings count here, so the batter's overall rating decides how well they attack or defend. The
     * ball's age, the bowler's tiredness, the weather, the phase and the landing don't count either, but like the
     * attribute-based calculator it allows for how set, tired and nervous the batter is and for the pressure on the
     * batting side, the keeper still decides how many byes get through, and the format still shapes how wickets fall
     * (see {@link DismissalMix}). A field other than the standard one trades wickets, runs and boundaries against it
     * as it does there, judged against the usual spread of shots since the landing doesn't count (see
     * {@link FieldOdds#relative}); the standard field changes nothing. The ground's boundary changes the 4s, the 6s and
     * the catches in the deep as it does there, against the usual spread of shots too (see {@link GroundOdds}). How
     * the batter reads the field counts too, by their overall rating.
     */
    @Override
    public BallResult calculateBall(Delivery delivery) {
        Player bowler = delivery.bowler();
        Player batter = delivery.batter();
        MatchType matchType = delivery.matchType();
        BattingAggression aggression = delivery.aggression();
        BallOdds odds = BallOdds.of(matchType, delivery.category());

        // Positive when the batter is better than the bowler, relative to an average match-up
        int edge = batter.battingAttributes().overallRating() + batter.form()
                - bowler.bowlingAttributes().overallRating() - bowler.form() - NEUTRAL_EDGE;

        int rating = batter.battingAttributes().overallRating();
        Approach chosen = Approach.of(aggression, rating)
                .times(Approach.of(delivery.reading(), rating));
        double calm = Temperament.calm(batter.battingAttributes());
        Approach settled = odds.temperament().whenFaced(chosen, delivery.batterState(), calm);
        Approach approach = odds.pressureOdds().underPressure(settled, delivery.pressure(), calm);
        // Every factor is exactly 1 for the standard field, so its balls draw and score exactly as before fields counted
        Approach field = FieldOdds.relative(delivery);
        // So is every factor for the reference ground, which is what other grounds are measured against
        GroundOdds ground = GroundOdds.of(delivery);
        Approach scoring = approach.withField(field).withField(ground.scoring());
        DismissalMix mix = odds.dismissals(DismissalMix.of(bowler.bowlingAttributes().style(), aggression,
                delivery.pitch(), matchType, AttributeBasedBallCalculator.NEW_BALL_OVERS));
        double catches = field.wicketFactor() * ground.wickets(mix, delivery);

        Extra extra = odds.extraOdds().extra(random, bowler.bowlingAttributes().style(), delivery.keeping());
        if (extra != null) {
            return odds.extraBall(random, extra, batter, edge, scoring);
        }
        return switch (odds.wicket(random, edge, approach, catches)) {
            case OUT -> wicket(random, batter, mix.withFewerCatches(catches));
            case CAUGHT_BY_THE_FIELD -> new BallResult(0, true, batter, WicketType.CAUGHT);
            case NOT_OUT -> new BallResult(odds.runOdds().runs(random, edge, scoring), false, batter, null);
        };
    }
}
