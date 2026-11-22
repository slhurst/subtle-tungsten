package org.merrihurst.subtletungsten.simulate.des;

import org.merrihurst.subtletungsten.model.players.Player;

import java.util.concurrent.TimeUnit;

public final class BowlerStartsRunUpEvent extends Event {

    public BowlerStartsRunUpEvent(int eventTime, DesBallCalculator manager) {
        super(eventTime, manager);
    }

    @Override
    public Event execute() {
        Player currentBowler = this.getManager().getCurrentBowler();
        // Run-ups always take 5 seconds
        int eventTime = (int) (getEventTime() + TimeUnit.SECONDS.toMillis(5));
        return new BowlerBowlsEvent(eventTime, currentBowler, getManager());
    }
}
