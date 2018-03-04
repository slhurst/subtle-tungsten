package org.merrihurst.gameengine.repository;

import com.google.common.eventbus.EventBus;
import org.jooq.DSLContext;
import org.jooq.Result;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.merrihurst.gameengine.db.ConnectionManager;
import org.merrihurst.gameengine.jooq.tables.records.ClientRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.merrihurst.gameengine.jooq.Tables.CLIENT;

public class ClientRepository {
    private final Logger logger = LoggerFactory.getLogger(ClientRepository.class);
    private final Map<UUID, String> clientIdToBaseEndpoint;
    private volatile boolean initialised = false;
    private EventBus reportingBus;

    public ClientRepository() {
        this.clientIdToBaseEndpoint = new HashMap<>();
    }

    private void initialise() {
        Result<ClientRecord> clientRecords = ConnectionManager.getContext().selectFrom(CLIENT).fetch();
        clientRecords.forEach(record -> clientIdToBaseEndpoint.put(UUID.fromString(record.getUuid()),
                                                                    record.getEndpoint()));
    }

    public UUID addClient(String baseEndpoint) {
        UUID newClientId = UUID.randomUUID();
        logger.debug("New client {} with endpoint {}", newClientId, baseEndpoint);
        clientIdToBaseEndpoint.put(newClientId, baseEndpoint);
        //TODO: add something to test endpoint, event to reporting bus
        return newClientId;
    }

    public String getAddress(UUID clientId) {
        // Do this eagerly perhaps?
        if (!initialised) {
            initialise();
        }

        return clientIdToBaseEndpoint.get(clientId);
    }
}
