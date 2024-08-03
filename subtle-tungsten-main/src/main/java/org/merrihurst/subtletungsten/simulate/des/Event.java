package org.merrihurst.subtletungsten.simulate.des;

public abstract class Event {
    private final int eventTime;
    private final DesBallCalculator manager;

    public Event(int eventTime, DesBallCalculator manager) {
        this.eventTime = eventTime;
        this.manager = manager;
    }

    public int getEventTime() {
        return eventTime;
    }


    /**
     * @return boolean to indicate whether the event could be executed successfully or not
     */
    public abstract Event execute();

    public DesBallCalculator getManager() {
        return manager;
    }
}
