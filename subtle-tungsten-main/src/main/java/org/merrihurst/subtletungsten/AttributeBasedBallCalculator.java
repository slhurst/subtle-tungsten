package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

/**
 * Like {@link ProbabilityBasedBallCalculator}, but matches the batter's specific abilities against the kind of bowler
 * they're facing rather than only comparing overall ratings:
 * <ul>
 *     <li>the batter's seam or spin ability counts, depending on whether the bowler bowls spin</li>
 *     <li>staying in depends on defensive ability, shading towards aggressive ability in shorter formats where batters
 *     take more risks</li>
 *     <li>scoring depends on aggressive ability</li>
 *     <li>a bowler quicker than is typical for their style is a little harder to face, and a slower one a little easier</li>
 * </ul>
 * A player whose specific abilities all equal their overall rating, bowling at their style's typical speed, gets the
 * same odds as from {@link ProbabilityBasedBallCalculator}.
 */
@Component
@Profile("!wicketOnly & !wicketLikely & !probabilityBased")
public class AttributeBasedBallCalculator implements BallCalculator {
    /**
     * The batting rating minus the bowling rating in an average match-up. The odds below are tuned to average cricket,
     * so a match-up with this edge gets them unchanged; this value was picked to keep the simulated averages where they
     * were under {@link ProbabilityBasedBallCalculator}, whose specific abilities don't count.
     */
    static final int NEUTRAL_EDGE = -3;

    /**
     * Bowling rating points per mph above the bowler's typical speed.
     */
    private static final double RATING_PER_MPH = 0.5;

    private final RandomGenerator random;

    public AttributeBasedBallCalculator() {
        this.random = RandomGenerator.getDefault();
    }

    public AttributeBasedBallCalculator(long seed) {
        this.random = RandomGeneratorFactory.getDefault().create(seed);
    }

    private record Odds(int ballsPerWicket, int[] runThresholds, double aggression) {
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType) {
        Odds odds = switch (matchType) {
            case TEST -> new Odds(60, new int[]{4, 118, 2, 32, 34, 54}, 0.2);
            case FIFTY_OVER -> new Odds(36, new int[]{2, 150, 8, 53, 8, 45}, 0.5);
            case TWENTY_OVER -> new Odds(17, new int[]{2, 80, 8, 30, 1, 20}, 0.8);
        };

        BattingAttributes batting = batter.battingAttributes();
        BowlingAttributes bowling = bowler.bowlingAttributes();
        double bowlingRating = bowlingRating(bowling);
        double againstStyle = bowling.style().isSpin() ? batting.spinAbility() : batting.seamAbility();
        double approach = batting.defensiveAbility() + (batting.aggressiveAbility() - batting.defensiveAbility()) * odds.aggression();

        // Positive when the batter is better than the bowler, relative to an average match-up
        double survivalEdge = (againstStyle + approach) / 2 - bowlingRating - NEUTRAL_EDGE;
        double scoringEdge = (againstStyle + batting.aggressiveAbility()) / 2 - bowlingRating - NEUTRAL_EDGE;

        if (wicket(odds.ballsPerWicket(), survivalEdge)) {
            return new BallResult(0, true, batter, getWicketType(random));
        }
        return new BallResult(runs(odds.runThresholds(), scoringEdge), false, batter, null);
    }

    private static double bowlingRating(BowlingAttributes bowling) {
        return bowling.overallRating() + (bowling.speedInMph() - bowling.style().typicalSpeedInMph()) * RATING_PER_MPH;
    }

    private boolean wicket(int ballsPerWicket, double edge) {
        double skillFactor = Math.clamp(1 - edge / 100.0, 0.4, 2.0); // better batters get out less often
        return random.nextDouble() < skillFactor / ballsPerWicket;
    }

    private int runs(int[] numbers, double edge) {
        double skillFactor = Math.clamp(1 + edge / 200.0, 0.7, 1.3); // better batters score off more balls
        if (random.nextDouble() < skillFactor / numbers[0]) {
            int numberOfRunsDecider = random.nextInt(numbers[1]);
            if (numberOfRunsDecider < numbers[2]) {
                return 6;
            } else if (numberOfRunsDecider < numbers[3]) {
                return 4;
            } else if (numberOfRunsDecider < numbers[4]) {
                return 3;
            } else if (numberOfRunsDecider < numbers[5]) {
                return 2;
            } else {
                return 1;
            }
        } else {
            return 0;
        }
    }
}
