package org.merrihurst.subtletungsten.simulate.des;

public class BallPitchesEvent extends Event {
    public BallPitchesEvent(int eventTime, DesBallCalculator manager) {
        super(eventTime, manager);
    }

    @Override
    public Event execute() {
        return new BatterMeetsBallEvent(this.getEventTime(), this.getManager());
    }
}
