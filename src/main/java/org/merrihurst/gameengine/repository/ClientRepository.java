package org.merrihurst.gameengine.repository;

import com.google.common.eventbus.EventBus;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ClientRepository {
    private final Map<UUID, String> clientIdToBaseEndpoint;
    private EventBus reportingBus;

    public ClientRepository() {
        this.clientIdToBaseEndpoint = new HashMap<>();
    }

    public UUID addClient(String baseEndpoint) {
        UUID newClientId = UUID.randomUUID();
        clientIdToBaseEndpoint.put(newClientId, baseEndpoint);
        //TODO: add something to test endpoint, event to reporting bus
        return newClientId;
    }

    public String getEndpoint(UUID clientId) {
        return clientIdToBaseEndpoint.get(clientId);
    }
}
