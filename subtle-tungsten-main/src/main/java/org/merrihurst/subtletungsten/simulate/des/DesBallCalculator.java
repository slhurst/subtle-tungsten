package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.BallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;

public class DesBallCalculator implements BallCalculator {

    /**
     * Decides what happens when the batter meets the ball. Always the attribute-based calculator: simulations build
     * their own seeded calculators, so the Spring profiles that pick the {@link BallCalculator} bean don't apply here.
     */
    private final BallCalculator outcomeCalculator;
    private Player currentBowler;
    private Player currentBatter;
    private final MatchType matchType;

    public DesBallCalculator(MatchType matchType, int seed) {
        this.matchType = matchType;
        this.outcomeCalculator = new AttributeBasedBallCalculator(seed);
    }

    @Override
    public BallResult calculateBall(Player bowler, Player batter, MatchType matchType) {
        this.currentBowler = bowler;
        this.currentBatter = batter;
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

    public MatchType getMatchType() {
        return matchType;
    }

    public BallCalculator getOutcomeCalculator() {
        return outcomeCalculator;
    }
}
