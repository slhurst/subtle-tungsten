package org.merrihurst.subtletungsten.repository;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ClientRepository {
    private final Map<UUID, String> clientIdToBaseEndpoint;

    public ClientRepository() {
        this.clientIdToBaseEndpoint = new ConcurrentHashMap<>();
    }

    public UUID addClient(String baseEndpoint) {
        UUID newClientId = UUID.randomUUID();
        clientIdToBaseEndpoint.put(newClientId, baseEndpoint);
        return newClientId;
    }

    public String getEndpoint(UUID clientId) {
        return clientIdToBaseEndpoint.get(clientId);
    }
}
