package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * Works out each ball by running it as a chain of events, from the bowler's run-up to the ball's result. It keeps the
 * ball being bowled in a field for the events to read, so it isn't thread-safe: each simulation uses its own.
 */
public class DesBallCalculator implements BallCalculator {

    /** Decides what happens when the batter meets the ball */
    private final BallCalculator outcomeCalculator;
    // The ball being bowled. Only set during calculateBall, the only time the events that read it run
    private Delivery currentDelivery;

    /**
     * Uses the attribute-based calculator for outcomes. Simulations build their own seeded calculators, so the Spring
     * profiles that pick the {@link BallCalculator} bean don't apply here; use the other constructor to choose.
     */
    public DesBallCalculator(int seed) {
        this(new AttributeBasedBallCalculator(seed));
    }

    public DesBallCalculator(BallCalculator outcomeCalculator) {
        this.outcomeCalculator = outcomeCalculator;
    }

    @Override
    public BallResult calculateBall(Delivery delivery) {
        this.currentDelivery = Objects.requireNonNull(delivery);
        Event nextEvent = new BowlerStartsRunUpEvent(0, this);
        while (!(nextEvent instanceof BallResultEvent ballResultEvent)) {
            nextEvent = nextEvent.execute();
        }
        return ballResultEvent.getBallResult();
    }

    /**
     * @return the ball being bowled, which the outcome calculator is given unchanged
     */
    public Delivery getCurrentDelivery() {
        return currentDelivery;
    }

    public Player getCurrentBowler() {
        return currentDelivery.bowler();
    }

    public BallCalculator getOutcomeCalculator() {
        return outcomeCalculator;
    }
}
