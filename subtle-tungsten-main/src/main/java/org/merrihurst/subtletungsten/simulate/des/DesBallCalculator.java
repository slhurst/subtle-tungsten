package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.BallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * Works out each ball by running it as a chain of events, from the bowler's run-up to the ball's result. It keeps the
 * ball being bowled in fields for the events to read, so it isn't thread-safe: each simulation uses its own.
 */
public class DesBallCalculator implements BallCalculator {

    /** Decides what happens when the batter meets the ball */
    private final BallCalculator outcomeCalculator;
    // The ball being bowled. Only set during calculateBall, the only time the events that read them run
    private Player currentBowler;
    private Player currentBatter;
    private BattingAggression currentAggression;
    private final MatchType matchType;

    /**
     * Uses the attribute-based calculator for outcomes. Simulations build their own seeded calculators, so the Spring
     * profiles that pick the {@link BallCalculator} bean don't apply here; use the other constructor to choose.
     */
    public DesBallCalculator(MatchType matchType, int seed) {
        this(matchType, new AttributeBasedBallCalculator(seed));
    }

    public DesBallCalculator(MatchType matchType, BallCalculator outcomeCalculator) {
        this.matchType = matchType;
        this.outcomeCalculator = outcomeCalculator;
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType, BattingAggression aggression) {
        this.currentBowler = bowler;
        this.currentBatter = batter;
        this.currentAggression = Objects.requireNonNull(aggression);
        Event nextEvent = new BowlerStartsRunUpEvent(0, this);
        while (!(nextEvent instanceof BallResultEvent ballResultEvent)) {
            nextEvent = nextEvent.execute();
        }
        return ballResultEvent.getBallResult();
    }

    public Player getCurrentBowler() {
        return currentBowler;
    }

    public Player getCurrentBatter() {
        return currentBatter;
    }

    /**
     * @return how the batter facing the current ball has been told to play
     */
    public BattingAggression getCurrentAggression() {
        return currentAggression;
    }

    public MatchType getMatchType() {
        return matchType;
    }

    public BallCalculator getOutcomeCalculator() {
        return outcomeCalculator;
    }
}
