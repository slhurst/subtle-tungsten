package org.merrihurst.gameengine.eventbased.event;

import org.merrihurst.gameengine.model.scorekeeping.Over;

import java.util.UUID;

public class OverCompletedEvent {
    private final long matchId;
    private final Over over;
    public final UUID clientId;

    public OverCompletedEvent(long matchId, Over over, UUID clientId) {
        this.matchId = matchId;
        this.over = over;
        this.clientId = clientId;
    }

    public long getMatchId() {
        return matchId;
    }

    public Over getOver() {
        return over;
    }
}
