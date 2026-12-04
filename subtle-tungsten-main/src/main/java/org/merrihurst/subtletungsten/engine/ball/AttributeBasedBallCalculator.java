package org.merrihurst.subtletungsten.engine.ball;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.merrihurst.subtletungsten.engine.ball.BallOdds.NEUTRAL_EDGE;

/**
 * Like {@link ProbabilityBasedBallCalculator}, but matches the batter's specific abilities against the kind of bowler
 * they're facing rather than only comparing overall ratings:
 * <ul>
 *     <li>the batter's seam or spin ability counts, depending on whether the bowler bowls spin</li>
 *     <li>staying in depends on defensive ability, shading towards aggressive ability in shorter formats where batters
 *     take more risks</li>
 *     <li>scoring depends on aggressive ability</li>
 *     <li>a bowler quicker than is typical for their style is a little harder to face, and a slower one a little easier</li>
 *     <li>a spinner is harder to face on a worn pitch that turns, and easier on a fresh one</li>
 *     <li>a seamer is harder to face on a fresh pitch with seam movement, and easier on a worn one</li>
 *     <li>any bowler is harder to face on a worn pitch with uneven bounce, and easier on a fresh one</li>
 *     <li>a spinner is harder to face when they turn the ball away from the bat (see
 *     {@link BowlingAttributes#turnsAwayFrom})</li>
 *     <li>a tired bowler is easier to face (see {@code Workload})</li>
 *     <li>a batter told to attack or defend shifts the odds by an amount depending on their aggressive or defensive
 *     ability (see {@link BallOdds.Approach})</li>
 *     <li>each player's {@link Player#form() form} for the match adds to all their batting abilities, or to their
 *     bowling rating</li>
 * </ul>
 * A player with no form, whose specific abilities all equal their overall rating, bowling at their style's typical
 * speed on a {@link PitchAttributes#MIDWAY} pitch, gets the same odds as from {@link ProbabilityBasedBallCalculator},
 * unless they're a spinner turning the ball away from the batter.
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

    /**
     * Bowling rating points a spinner gains per point of {@link PitchAttributes#spin()} above a midway pitch's, or
     * loses per point below. The pitch's spin rises steadily over a match, so the gains late on cancel out the losses
     * early on and spinners do about as well over a whole match as they did before the pitch counted. A fresh pitch
     * costs a spinner 12 points and a fully worn one gives them 12.
     */
    static final double RATING_PER_SPIN_POINT = 0.4;

    /**
     * Bowling rating points every bowler gains per point of {@link PitchAttributes#unevenBounce()} above a midway
     * pitch's, or loses per point below. As with spin, uneven bounce rises steadily over a match, so batting is harder
     * late on and easier early on but about as hard over a whole match as before the pitch counted. A fresh pitch
     * costs a bowler 10 points and a fully worn one gives them 10. It shares its value with
     * {@link #RATING_PER_SPIN_POINT} only by coincidence; the two are tuned independently.
     */
    static final double RATING_PER_BOUNCE_POINT = 0.4;

    /**
     * Bowling rating points a seamer gains per point of {@link PitchAttributes#seamMovement()} above a midway pitch's,
     * or loses per point below. Seam movement falls steadily over a match, so seamers gain early on what they lose
     * late on and do about as well over a whole match as they did before the pitch counted. A fresh pitch gives a
     * seamer 10 points and a fully worn one costs them 10. Like the other pitch rates, it's tuned independently.
     */
    static final double RATING_PER_SEAM_POINT = 0.4;

    /**
     * Bowling rating points a spinner gains against a batter they turn the ball away from. It's a small edge, as
     * batters at this level are used to facing turn both ways. Turning in costs nothing: it brings bowled and LBW into
     * play, which roughly makes up for being easier to score off. So spinners do a little better overall than before
     * handedness counted.
     */
    static final double RATING_FOR_TURNING_AWAY = 5;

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
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                  PitchAttributes pitch, int ballsFaced) {
        return calculateBall(bowler, batter, matchType, aggression, pitch, ballsFaced, 0);
    }

    /**
     * @param fatigue taken straight off the bowler's rating, so a tired bowler is easier to face in every way
     */
    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression,
                                    PitchAttributes pitch, int ballsFaced, double fatigue) {
        BallOdds odds = BallOdds.of(matchType);

        BattingAttributes batting = batter.battingAttributes();
        BowlingAttributes bowling = bowler.bowlingAttributes();
        double bowlingRating = bowlingRating(bowling, pitch, batting.hand()) + bowler.form() - fatigue;
        double againstStyle = bowling.style().isSpin() ? batting.spinAbility() : batting.seamAbility();
        double approach = batting.defensiveAbility()
                + (batting.aggressiveAbility() - batting.defensiveAbility()) * aggression(matchType);

        // Positive when the batter is better than the bowler, relative to an average match-up. Technique against
        // this kind of bowling and the batter's approach are weighted equally: neither obviously dominates, and an
        // equal split keeps a flat-ability player's edge equal to their overall rating's. Form lifts every ability
        // alike, so it adds to both edges in full.
        double survivalEdge = (againstStyle + approach) / 2 + batter.form() - bowlingRating - NEUTRAL_EDGE;
        double scoringEdge = (againstStyle + batting.aggressiveAbility()) / 2 + batter.form() - bowlingRating - NEUTRAL_EDGE;

        BallOdds.Approach chosen = odds.whenFaced(BallOdds.Approach.of(aggression, batting), ballsFaced);

        if (odds.wicket(random, survivalEdge, chosen)) {
            return new BallResult(0, true, batter, getWicketType(random, bowler, aggression, pitch));
        }
        return new BallResult(odds.runs(random, scoringEdge, chosen), false, batter, null);
    }

    private static double bowlingRating(BowlingAttributes bowling, PitchAttributes pitch, BattingHand hand) {
        // The pitch adjustments add nothing on a midway pitch, leaving the rating exactly as it was, so seeded
        // simulations don't change
        double rating = bowling.overallRating()
                + (bowling.speedInMph() - bowling.style().typicalSpeedInMph()) * RATING_PER_MPH
                + (pitch.unevenBounce() - PitchAttributes.MIDWAY.unevenBounce()) * RATING_PER_BOUNCE_POINT;
        if (bowling.style().isSpin()) {
            return rating + (pitch.spin() - PitchAttributes.MIDWAY.spin()) * RATING_PER_SPIN_POINT
                    + (bowling.turnsAwayFrom(hand) ? RATING_FOR_TURNING_AWAY : 0);
        }
        return rating + (pitch.seamMovement() - PitchAttributes.MIDWAY.seamMovement()) * RATING_PER_SEAM_POINT;
    }
}
