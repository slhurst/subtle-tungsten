package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.model.BallResult;

public final class BallResultEvent extends Event {
    private final BallResult ballResult;

    public BallResultEvent(int eventTime, DesBallCalculator manager, BallResult ballResult) {
        super(eventTime, manager);
        this.ballResult = ballResult;
    }

    @Override
    public Event execute() {
        return null;
    }

    public BallResult getBallResult() {
        return ballResult;
    }
}
