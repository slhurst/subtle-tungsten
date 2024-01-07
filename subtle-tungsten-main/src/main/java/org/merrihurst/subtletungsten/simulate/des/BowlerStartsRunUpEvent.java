package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.model.players.Bowler;

import java.util.concurrent.TimeUnit;

public class BowlerStartsRunUpEvent extends Event {

    private final EventScheduler scheduler;
    private final DesBallCalculator manager;
    public BowlerStartsRunUpEvent(int eventTime, EventScheduler scheduler, DesBallCalculator manager) {
        super(eventTime);
        this.scheduler = scheduler;
        this.manager = manager;
    }

    @Override
    public boolean execute() {
        Bowler currentBowler = manager.getCurrentBowler();
        // Run-ups always take 5 seconds
        int eventTime = (int) (getEventTime() + TimeUnit.SECONDS.toMillis(5));
        scheduler.add(new BowlerBowlsEvent(eventTime, currentBowler));
        scheduler.advanceTimeTo(eventTime);
        return true;
    }
}
