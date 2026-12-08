package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * What a bowler knows when deciding where to bowl the next ball, and when bowling it. It holds only what they can see
 * or feel, so nothing hidden in the pitch can shape a plan. What they come to see of the pitch, such as cracks and
 * rough, belongs here as new components, each with a {@code with} method and a default in {@link #of} of there being
 * none, so that code which doesn't care about it is left alone.
 *
 * @param batter  the batter on strike, whose hand and known weaknesses the bowler aims at
 * @param phase   the phase of the innings
 * @param ballAge how many overs old the ball is
 * @param fatigue the bowling rating points the bowler has lost to tiredness
 * @param weather the weather the ball is bowled in
 */
public record BowlingSituation(Player bowler, Player batter, InningsPhase phase, int ballAge, double fatigue,
                               Weather weather) {

    public BowlingSituation {
        Objects.requireNonNull(bowler, "bowler");
        Objects.requireNonNull(batter, "batter");
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(weather, "weather");
        if (ballAge < 0 || fatigue < 0) {
            throw new IllegalArgumentException("Ball age and fatigue can't be negative: " + ballAge + ", " + fatigue);
        }
    }

    /**
     * A situation that calls for nothing special: no phase, a ball no longer new, a fresh bowler and neutral weather.
     */
    public static BowlingSituation of(Player bowler, Player batter) {
        return new BowlingSituation(bowler, batter, InningsPhase.NONE, AttributeBasedBallCalculator.NEW_BALL_OVERS, 0,
                Weather.NEUTRAL);
    }

    public BowlingSituation withPhase(InningsPhase phase) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather);
    }

    public BowlingSituation withBallAge(int ballAge) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather);
    }

    public BowlingSituation withFatigue(double fatigue) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather);
    }

    public BowlingSituation withWeather(Weather weather) {
        return new BowlingSituation(bowler, batter, phase, ballAge, fatigue, weather);
    }
}
