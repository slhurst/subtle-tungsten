package org.merrihurst.subtletungsten.api.dto.toserver;

import java.util.UUID;

public class StartMatch {
    public UUID clientId;
    public long playerTeamId;
    public long oppositionTeamId;

    public StartMatch() {}

    public StartMatch(UUID clientId, long playerTeamId, long oppositionTeamId) {
        this.clientId = clientId;
        this.playerTeamId = playerTeamId;
        this.oppositionTeamId = oppositionTeamId;
    }
}
