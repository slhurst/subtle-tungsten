package org.merrihurst.gameengine.db;

import com.google.common.eventbus.Subscribe;
import org.merrihurst.gameengine.eventbased.event.ClientRegisteredEvent;
import org.merrihurst.gameengine.eventbased.event.NewMatchCreatedEvent;

import java.sql.SQLException;

import static org.merrihurst.gameengine.jooq.Tables.CLIENT;
import static org.merrihurst.gameengine.jooq.Tables.MATCH;

public class PersistenceHandler {

    public PersistenceHandler() throws SQLException {
    }

    @Subscribe
    public void handle(ClientRegisteredEvent event) {
        //TODO: (maybe the jooq generation should be part of the build or at least verified in it)

        ConnectionManager.getContext().insertInto(CLIENT, CLIENT.UUID, CLIENT.ENDPOINT)
                .values(event.clientId.toString(), event.endpoint)
                .execute();
    }

    @Subscribe
    public void handle(NewMatchCreatedEvent matchCreatedEvent) {
        int result = ConnectionManager.getContext().insertInto(MATCH, MATCH.ID, MATCH.CLIENT_ID, MATCH.HOME_TEAM_ID, MATCH.AWAY_TEAM_ID)
                .values(matchCreatedEvent.matchId, matchCreatedEvent.clientId.toString(), matchCreatedEvent.team1Id, matchCreatedEvent.team2Id)
                .execute();
    }
}
