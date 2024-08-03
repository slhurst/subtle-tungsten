package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.BallCalculator;
import org.merrihurst.subtletungsten.ProbabilityBasedBallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;

public class DesBallCalculator implements BallCalculator {

    private final ProbabilityBasedBallCalculator probabilityBasedBallCalculator;
    private Player currentBowler;
    private Player currentBatter;
    private final MatchType matchType;

    public DesBallCalculator(MatchType matchType, int seed) {
        this.matchType = matchType;
        this.probabilityBasedBallCalculator = new ProbabilityBasedBallCalculator(seed);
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

    public ProbabilityBasedBallCalculator getProbabilityBasedBallCalculator() {
        return probabilityBasedBallCalculator;
    }
}
