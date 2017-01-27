package org.merrihurst.gameengine.eventbased.event;

import org.merrihurst.gameengine.model.scorekeeping.Innings;

public class InningsCompletedEvent {
    private final long matchId;
    private final Innings innings;

    public InningsCompletedEvent(long matchId, Innings innings) {
        this.matchId = matchId;
        this.innings = innings;
    }

    public long getMatchId() {
        return matchId;
    }

    public Innings getInnings() {
        return innings;
    }
}
