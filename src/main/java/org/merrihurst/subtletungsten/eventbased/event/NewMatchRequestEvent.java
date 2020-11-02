package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.players.Team;

import java.util.UUID;

public class NewMatchRequestEvent {
    private final UUID clientID;
    private final Team team1;
    private final Team team2;

    public NewMatchRequestEvent(UUID clientID, Team team1, Team team2) {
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
