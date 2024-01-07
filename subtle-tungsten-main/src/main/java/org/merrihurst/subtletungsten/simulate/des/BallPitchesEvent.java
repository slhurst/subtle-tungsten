package org.merrihurst.subtletungsten.simulate.des;

public class BallPitchesEvent extends Event {
    public BallPitchesEvent(int eventTime) {
        super(eventTime);
    }

    @Override
    public boolean execute() {
        return false;
    }
}
