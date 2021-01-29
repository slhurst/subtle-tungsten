package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.model.players.Team;

public class MatchStarted {
    public long matchId;
    public Team playerTeam;
    public Team oppositionTeam;

    public MatchStarted() {}

    public MatchStarted(long matchId, Team playerTeam, Team oppositionTeam) {
        this.matchId = matchId;
        this.playerTeam = playerTeam;
        this.oppositionTeam = oppositionTeam;
    }
}
