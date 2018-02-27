package org.merrihurst.gameengine.persistence;

import com.google.common.eventbus.Subscribe;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.merrihurst.gameengine.eventbased.event.ClientRegisteredEvent;
import org.merrihurst.gameengine.eventbased.event.NewMatchCreatedEvent;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import static org.merrihurst.gameengine.jooq.Tables.CLIENT;
import static org.merrihurst.gameengine.jooq.Tables.MATCH;

public class PersistenceHandler {

    private final Connection conn;

    public PersistenceHandler(String dbUrl) throws SQLException {
        conn = DriverManager.getConnection(dbUrl);
    }

    @Subscribe
    public void handle(ClientRegisteredEvent event) {
        DSLContext context = DSL.using(conn, SQLDialect.SQLITE);
        //TODO: (maybe the jooq generation should be part of the build or at least verified in it)

        context.insertInto(CLIENT, CLIENT.UUID, CLIENT.ENDPOINT)
                .values(event.clientId.toString(), event.endpoint)
                .execute();
    }

    @Subscribe
    public void handle(NewMatchCreatedEvent matchCreatedEvent) {
        DSLContext context = DSL.using(conn, SQLDialect.SQLITE);
        context.insertInto(MATCH, MATCH.CLIENT_ID, MATCH.HOME_TEAM_ID, MATCH.AWAY_TEAM_ID)
                .values(matchCreatedEvent.clientId.toString(), matchCreatedEvent.team1Id, matchCreatedEvent.team2Id)
                .execute();
    }
}
