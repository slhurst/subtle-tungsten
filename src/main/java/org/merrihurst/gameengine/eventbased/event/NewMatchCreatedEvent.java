package org.merrihurst.gameengine.eventbased.event;

import java.util.UUID;

public class NewMatchCreatedEvent {
    public final UUID clientId;
    public final long matchId;
    public final long team1Id;
    public final long team2Id;

    public NewMatchCreatedEvent(UUID clientId, long matchId, long team1Id, long team2Id) {
        this.clientId = clientId;
        this.matchId = matchId;
        this.team1Id = team1Id;
        this.team2Id = team2Id;
    }
}
