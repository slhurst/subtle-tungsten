package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.UUID;

public class OverCompletedEvent {
    private final UUID clientId;
    private final long matchId;
    private final Over over;

    public OverCompletedEvent(UUID clientId, long matchId, Over over) {
        this.clientId = clientId;
        this.matchId = matchId;
        this.over = over;
    }

    public long getMatchId() {
        return matchId;
    }

    public Over getOver() {
        return over;
    }

    public UUID getClientId() {
        return clientId;
    }
}
