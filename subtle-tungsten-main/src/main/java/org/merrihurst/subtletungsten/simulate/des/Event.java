package org.merrihurst.subtletungsten.simulate.des;

public abstract class Event {
    private final int eventTime;

    public Event(int eventTime) {
        this.eventTime = eventTime;
    }

    public int getEventTime() {
        return eventTime;
    }


    /**
     * @return boolean to indicate whether the event could be executed successfully or not
     */
    public abstract boolean execute();
}
