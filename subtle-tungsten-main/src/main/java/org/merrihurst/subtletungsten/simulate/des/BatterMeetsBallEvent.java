package org.merrihurst.subtletungsten.simulate.des;

public final class BatterMeetsBallEvent extends Event {

    public BatterMeetsBallEvent(int eventTime, DesBallCalculator manager) {
        super(eventTime, manager);
    }

    @Override
    public Event execute() {
        DesBallCalculator manager = getManager();
        return new BallResultEvent(getEventTime(), manager, manager.getProbabilityBasedBallCalculator().calculateBall(manager.getCurrentBowler(), manager.getCurrentBatter(), manager.getMatchType()));
    }
}
