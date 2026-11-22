package org.merrihurst.subtletungsten.simulate.des;

public abstract sealed class Event
        permits BowlerStartsRunUpEvent, BowlerBowlsEvent, BallPitchesEvent, BatterMeetsBallEvent, BallResultEvent {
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
     * @return the next event in the simulation, or {@code null} if this is the final event
     */
    public abstract Event execute();

    public DesBallCalculator getManager() {
        return manager;
    }
}
