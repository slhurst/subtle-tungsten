package org.merrihurst.subtletungsten.eventbased.event;

import org.merrihurst.subtletungsten.model.players.Team;

import java.util.UUID;

public class NewInningsEvent {
    private final UUID clientId;
    private final long matchId;
    private final Team bowlingTeam;
    private final Team battingTeam;

    public NewInningsEvent(UUID clientId, long matchId, Team bowlingTeam, Team battingTeam) {
        this.clientId = clientId;
        this.matchId = matchId;
        this.bowlingTeam = bowlingTeam;
        this.battingTeam = battingTeam;
    }

    public long getMatchId() {
        return matchId;
    }

    public Team getBowlingTeam() {
        return bowlingTeam;
    }

    public Team getBattingTeam() {
        return battingTeam;
    }

    public UUID getClientId() {
        return clientId;
    }
}
