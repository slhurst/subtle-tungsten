package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.scorekeeping.Over;

public class OverCompletedEvent {
    private final long matchId;
    private final Over over;

    public OverCompletedEvent(long matchId, Over over) {
        this.matchId = matchId;
        this.over = over;
    }

    public long getMatchId() {
        return matchId;
    }

    public Over getOver() {
        return over;
    }
}
