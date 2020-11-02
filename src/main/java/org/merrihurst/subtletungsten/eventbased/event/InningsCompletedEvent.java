package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.UUID;

public class InningsCompletedEvent {
    public final UUID clientId;
    public final long matchId;
    public final Innings innings;

    public InningsCompletedEvent(UUID clientId, long matchId, Innings innings) {
        this.clientId = clientId;
        this.matchId = matchId;
        this.innings = innings;
    }
}
