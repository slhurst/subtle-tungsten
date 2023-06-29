package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.model.MatchType;

import java.util.UUID;

public class StartMatch {
    public UUID clientId;
    public long playerTeamId;
    public long oppositionTeamId;
    public MatchType type;

    public StartMatch() {}

    public StartMatch(UUID clientId, long playerTeamId, long oppositionTeamId, MatchType type) {
        this.clientId = clientId;
        this.playerTeamId = playerTeamId;
        this.oppositionTeamId = oppositionTeamId;
        this.type = type;
    }
}
