package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.merrihurst.subtletungsten.BallOdds.NEUTRAL_EDGE;

/**
 * Like {@link ProbabilityBasedBallCalculator}, but matches the batter's specific abilities against the kind of bowler
 * they're facing rather than only comparing overall ratings:
 * <ul>
 *     <li>the batter's seam or spin ability counts, depending on whether the bowler bowls spin</li>
 *     <li>staying in depends on defensive ability, shading towards aggressive ability in shorter formats where batters
 *     take more risks</li>
 *     <li>scoring depends on aggressive ability</li>
 *     <li>a bowler quicker than is typical for their style is a little harder to face, and a slower one a little easier</li>
 *     <li>a batter told to attack or defend shifts the odds by an amount depending on their aggressive or defensive
 *     ability (see {@link BallOdds.Approach})</li>
 * </ul>
 * A player whose specific abilities all equal their overall rating, bowling at their style's typical speed, gets the
 * same odds as from {@link ProbabilityBasedBallCalculator}.
 */
@Component
@Profile("!wicketOnly & !wicketLikely & !probabilityBased")
public class AttributeBasedBallCalculator implements BallCalculator {
    /**
     * Bowling rating points per mph above the bowler's typical speed. Not clamped here: {@link BowlingAttributes}
     * limits speeds to 30–105 mph, so the adjustment ranges from -30 (a fast bowler at 30 mph) to +27.5 (a wrist
     * spinner at 105 mph), and {@link BallOdds} clamps the edge's final effect on the odds.
     */
    private static final double RATING_PER_MPH = 0.5;

    private final RandomGenerator random;

    public AttributeBasedBallCalculator() {
        this.random = RandomGenerator.getDefault();
    }

    public AttributeBasedBallCalculator(long seed) {
        this.random = RandomGeneratorFactory.getDefault().create(seed);
    }

    /**
     * How far staying in depends on aggressive rather than defensive ability: 0 is all defence, 1 all aggression.
     */
    static double aggression(MatchType matchType) {
        return switch (matchType) {
            case TEST -> 0.2;
            case FIFTY_OVER -> 0.5;
            case TWENTY_OVER -> 0.8;
        };
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType) {
        return calculateBall(bowler, batter, matchType, BattingAggression.NEUTRAL);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression) {
        BallOdds odds = BallOdds.of(matchType);

        BattingAttributes batting = batter.battingAttributes();
        BowlingAttributes bowling = bowler.bowlingAttributes();
        double bowlingRating = bowlingRating(bowling);
        double againstStyle = bowling.style().isSpin() ? batting.spinAbility() : batting.seamAbility();
        double approach = batting.defensiveAbility()
                + (batting.aggressiveAbility() - batting.defensiveAbility()) * aggression(matchType);

        // Positive when the batter is better than the bowler, relative to an average match-up. Technique against
        // this kind of bowling and the batter's approach are weighted equally: neither obviously dominates, and an
        // equal split keeps a flat-ability player's edge equal to their overall rating's.
        double survivalEdge = (againstStyle + approach) / 2 - bowlingRating - NEUTRAL_EDGE;
        double scoringEdge = (againstStyle + batting.aggressiveAbility()) / 2 - bowlingRating - NEUTRAL_EDGE;

        BallOdds.Approach chosen = BallOdds.Approach.of(aggression,
                aggression == BattingAggression.DEFEND ? batting.defensiveAbility() : batting.aggressiveAbility());

        if (odds.wicket(random, survivalEdge, chosen)) {
            return new BallResult(0, true, batter, getWicketType(random));
        }
        return new BallResult(odds.runs(random, scoringEdge, chosen), false, batter, null);
    }

    private static double bowlingRating(BowlingAttributes bowling) {
        return bowling.overallRating() + (bowling.speedInMph() - bowling.style().typicalSpeedInMph()) * RATING_PER_MPH;
    }
}
