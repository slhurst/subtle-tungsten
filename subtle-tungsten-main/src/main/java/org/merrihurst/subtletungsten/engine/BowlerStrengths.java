package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BowlerCraft;
import org.merrihurst.subtletungsten.engine.ball.Breeze;
import org.merrihurst.subtletungsten.engine.ball.PinkBall;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.function.ToDoubleFunction;

/**
 * The rating points the computer's captain adds to a bowler for how their strengths suit the next over, on top of
 * what {@link BasedOnPreviousSpellBowlerChooser} expects of any bowler of their style:
 * <ul>
 *     <li>the weather, which anyone can see: seamers under cloud rather than clear skies, and whoever suffers least
 *     from the dew;</li>
 *     <li>a day-night match's pink ball, which is the seamers' under the lights;</li>
 *     <li>a big swinger with the new ball or under cloud;</li>
 *     <li>a bowler who moves the ball a lot when the ball or the expected pitch helps that, and one who doesn't when
 *     it won't;</li>
 *     <li>an accurate bowler when there's a run of dot balls to keep going, or a settled partnership to tie down.</li>
 *     <li>the wind, and which end the over is bowled from: a quick with it behind them, a spinner into it, and whoever
 *     swings the ball the way it blows (see {@link Breeze#endPreference});</li>
 * </ul>
 * Apart from the weather and the pink ball, which are worth nothing in an ordinary match under neutral skies, each
 * counts only the gap between a bowler's accuracy or movement and their overall rating. So bowlers nobody has rated for
 * those are chosen as they were before.
 * <p>
 * The values of conditions are the attribute-based calculator's, so the captain judges them about right; with the
 * other calculators they're only a captain's hunch.
 */
final class BowlerStrengths {

    /**
     * Rating points per point of movement above the overall rating that the captain credits a seamer with when going
     * after wickets with a swinging ball, brand new or under an overcast sky. It matches what movement is always worth
     * against staying in, which the captain otherwise ignores, as the overall rating is their guide until the ball
     * swings.
     */
    static final double SWING_PREFERENCE = AttributeBasedBallCalculator.MOVEMENT_WEIGHT;

    /**
     * Rating points per point of accuracy above the overall rating that the captain credits a bowler with when looking
     * to build pressure. It matches what accuracy is worth against scoring.
     */
    static final double PRESSURE_PREFERENCE = AttributeBasedBallCalculator.ACCURACY_WEIGHT;

    private BowlerStrengths() {
    }

    /**
     * @param previousOvers the overs of the innings so far
     * @return the rating points to add to each bowler for the over after them
     */
    static ToDoubleFunction<Player> preference(MatchStage stage, ImmutableList<Over> previousOvers) {
        return preference(stage, previousOvers, NewBallRule.ballFor(stage.matchType(), previousOvers).age());
    }

    /**
     * As {@link #preference(MatchStage, ImmutableList)}, for a caller that has already asked how old the ball is.
     *
     * @param ballAge the age in overs of the ball in use after {@code previousOvers}
     */
    static ToDoubleFunction<Player> preference(MatchStage stage, ImmutableList<Over> previousOvers, int ballAge) {
        Pressure pressure = Pressure.afterOvers(previousOvers);
        boolean buildPressure = pressure.building(stage.matchType()) || pressure.settledPartnership(stage.matchType());
        Breeze breeze = Breeze.of(stage.weather().wind(), End.of(previousOvers.size()).opposite());
        return bowler -> preference(bowler.bowlingAttributes(), stage, ballAge, buildPressure)
                + breeze.endPreference(bowler.bowlingAttributes(), ballAge, stage.weather().light());
    }

    private static double preference(BowlingAttributes bowling, MatchStage stage, int ballAge, boolean buildPressure) {
        // How much more than usual the conditions that help movement are worth to this bowler, negative if less
        double extraMovement = AttributeBasedBallCalculator.movementFactor(bowling) - 1;
        double preference = AttributeBasedBallCalculator.weatherRating(bowling, stage.weather())
                + PinkBall.lightRating(bowling, ballAge, stage.weather().light())
                + extraMovement * BasedOnPreviousSpellBowlerChooser.pitchPreference(bowling, stage);
        if (!bowling.style().isSpin()) {
            double newness = Math.clamp(1 - ballAge / (double) AttributeBasedBallCalculator.NEW_BALL_OVERS, 0, 1);
            double swinging = stage.weather().sky() == Weather.Sky.OVERCAST ? 1 : newness;
            // The new ball and the clouds are worth what the seamer's swing makes of them
            double extraSwing = BowlerCraft.swingFactor(bowling) - 1;
            preference += extraSwing * AttributeBasedBallCalculator.ballAgeRating(bowling.style(), ballAge)
                    + swinging * (bowling.swing() - bowling.overallRating()) * SWING_PREFERENCE;
        }
        if (buildPressure) {
            preference += (bowling.accuracy() - bowling.overallRating()) * PRESSURE_PREFERENCE;
        }
        return preference;
    }
}
