package org.merrihurst.gameengine.eventbased.event;

import org.merrihurst.gameengine.model.players.Team;

import java.util.UUID;

/**
 * Created by sam on 31/07/17.
 */
public class NewMatchEvent {
    private final UUID clientID;
    private final Team team1;
    private final Team team2;

    public NewMatchEvent(UUID clientID, Team team1, Team team2) {
        this.clientID = clientID;
        this.team1 = team1;
        this.team2 = team2;
    }

    public UUID getClientID() {
        return clientID;
    }

    public Team getTeam1() {
        return team1;
    }

    public Team getTeam2() {
        return team2;
    }
}
