package org.merrihurst.gameengine.eventbased.event;

import org.merrihurst.gameengine.model.scorekeeping.Innings;

import java.util.UUID;

public class InningsCompletedEvent {
    private final UUID clientId;
    private final long matchId;
    private final Innings innings;

    public InningsCompletedEvent(UUID clientId, long matchId, Innings innings) {
        this.clientId = clientId;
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
