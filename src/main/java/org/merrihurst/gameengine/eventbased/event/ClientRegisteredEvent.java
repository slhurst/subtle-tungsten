package org.merrihurst.gameengine.eventbased.event;

import java.util.UUID;

public class ClientRegisteredEvent {
    public final UUID clientId;
    public final String endpoint;

    public ClientRegisteredEvent(UUID clientId, String endpoint) {
        this.clientId = clientId;
        this.endpoint = endpoint;
    }
}
