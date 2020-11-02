package org.merrihurst.subtletungsten.eventbased.event;

import java.util.UUID;

public class NewMatchCreatedEvent {
    public final UUID clientId;
    public final long matchId;

    public NewMatchCreatedEvent(UUID clientId, long matchId) {
        this.clientId = clientId;
        this.matchId = matchId;
    }
}
